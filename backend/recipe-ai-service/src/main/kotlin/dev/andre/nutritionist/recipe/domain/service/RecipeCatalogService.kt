package dev.andre.nutritionist.recipe.domain.service

import com.budgetntr.proto.recipe.v1.RecipeIngredientProto
import dev.andre.nutritionist.media.SanitizedImage
import dev.andre.nutritionist.recipe.domain.model.TargetNutrition
import dev.andre.nutritionist.recipe.infrastructure.redis.RedisMenuStore
import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import dev.andre.nutritionist.recipe.persistence.entity.RecipeEntity
import dev.andre.nutritionist.recipe.persistence.entity.RecipeImageEntity
import dev.andre.nutritionist.recipe.persistence.entity.RecipeIngredientEntity
import dev.andre.nutritionist.recipe.persistence.repository.KeysetSearchResult
import dev.andre.nutritionist.recipe.persistence.repository.RecipeImageRepository
import dev.andre.nutritionist.recipe.persistence.repository.RecipeRepository
import dev.andre.nutritionist.recipe.persistence.repository.RecipeSearchCriteria
import dev.andre.nutritionist.recipe.persistence.repository.RecipeSearchRepository
import dev.andre.nutritionist.recipe.persistence.repository.TrustedAuthorRepository
import org.hibernate.Hibernate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

private const val PUBLIC = "PUBLIC"
private const val PRIVATE = "PRIVATE"

@Service
class RecipeCatalogService(
    private val recipeRepository: RecipeRepository,
    private val recipeSearchRepository: RecipeSearchRepository,
    private val coachingAccessService: CoachingAccessService,
    private val redisStore: RedisMenuStore,
    private val recipeImages: RecipeImageRepository,
    private val trustedAuthors: TrustedAuthorRepository,
    private val cardMarks: CardMarkService,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Transactional(readOnly = true)
    fun searchRecipes(
        query: String?,
        authorType: String?,
        visibility: String?,
        pageSize: Int,
        pageToken: String?,
        authContext: AuthContext,
        sourceAndBounds: RecipeSearchCriteria = RecipeSearchCriteria(),
    ): KeysetSearchResult<RecipeEntity> {
        val currentUserId = authContext.userId
        val allowedRecipeIds =
            currentUserId?.let {
                coachingAccessService.getAllowedTargetIds(it, "RECIPE")
            } ?: emptySet()

        val parsedAuthorType =
            authorType
                ?.takeIf { it.isNotBlank() && it != "AUTHOR_TYPE_UNSPECIFIED" }
                ?.removePrefix("AUTHOR_TYPE_")

        val parsedVisibility =
            visibility
                ?.takeIf { it.isNotBlank() && it != "CONTENT_VISIBILITY_UNSPECIFIED" }
                ?.removePrefix("CONTENT_VISIBILITY_")

        val criteria =
            sourceAndBounds.copy(
                query = query,
                authorType = parsedAuthorType,
                visibility = parsedVisibility,
                currentUserId = currentUserId,
                allowedRecipeIds = allowedRecipeIds,
                pageSize = pageSize,
                pageToken = pageToken,
            )
        val result = recipeSearchRepository.searchRecipes(criteria)
        // Отметки и состав читаются внутри транзакции пакетными запросами (@BatchSize). Состав нужен
        // приложению, чтобы найденный рецепт открывался и без связи.
        result.items.forEach {
            Hibernate.initialize(it.tags)
            Hibernate.initialize(it.ingredients)
        }
        return result
    }

    @Transactional(readOnly = true)
    fun getRecipe(
        recipeId: UUID,
        authContext: AuthContext,
    ): RecipeEntity {
        val recipe =
            recipeRepository.findWithIngredientsById(recipeId)
                ?: throw NoSuchElementException("Recipe with id $recipeId not found")

        checkReadAccess(recipe, authContext)
        Hibernate.initialize(recipe.tags)
        return recipe
    }

    /** Записывает КБЖУ ингредиентам, сохранённым без них, и пересчитывает рецепт. */
    @Transactional
    fun fillIngredientNutrition(
        recipeId: UUID,
        known: Map<UUID, TargetNutrition>,
        authContext: AuthContext,
    ): RecipeEntity {
        val recipe =
            recipeRepository.findWithIngredientsById(recipeId)
                ?: throw NoSuchElementException("Recipe with id $recipeId not found")
        checkReadAccess(recipe, authContext)
        recipe.ingredients.forEach { item ->
            val facts = item.productId?.let(known::get) ?: return@forEach
            val values = listOf(item.caloriesPer100g, item.proteinsPer100g, item.fatsPer100g, item.carbsPer100g)
            if (values.any { it != null && it.signum() > 0 }) return@forEach
            item.caloriesPer100g = facts.calories.toScaled()
            item.proteinsPer100g = facts.proteinsGrams.toScaled()
            item.fatsPer100g = facts.fatsGrams.toScaled()
            item.carbsPer100g = facts.carbsGrams.toScaled()
        }
        val weight = recipe.ingredients.sumOf { it.weightGrams }
        if (weight.signum() > 0) {
            fun per100(value: (RecipeIngredientEntity) -> BigDecimal?): BigDecimal =
                recipe.ingredients
                    .sumOf { (value(it) ?: BigDecimal.ZERO) * it.weightGrams }
                    .divide(weight, 2, RoundingMode.HALF_UP)
            recipe.caloriesPer100g = per100 { it.caloriesPer100g }
            recipe.proteinsPer100g = per100 { it.proteinsPer100g }
            recipe.fatsPer100g = per100 { it.fatsPer100g }
            recipe.carbsPer100g = per100 { it.carbsPer100g }
            recipe.updatedAt = Instant.now()
        }
        return recipeRepository.save(recipe)
    }

    private fun Double.toScaled(): BigDecimal = BigDecimal.valueOf(this).setScale(2, RoundingMode.HALF_UP)

    @Transactional
    fun createRecipe(
        title: String,
        description: String?,
        instructions: String?,
        visibility: String,
        servingsCount: Int,
        ingredients: List<RecipeIngredientProto>,
        authContext: AuthContext,
        tags: Set<String> = emptySet(),
        recipeId: UUID? = null,
        originId: UUID? = null,
    ): RecipeEntity {
        val currentUserId = checkNotNull(authContext.userId) { "Authentication required to create recipe" }
        // Повтор запроса с тем же идентификатором не создаёт второй рецепт, а доводит первый до присланного.
        val existing = recipeId?.let { recipeRepository.findWithIngredientsById(it) }
        if (existing != null) {
            if (existing.authorId != currentUserId) throw SecurityException("Recipe id ${existing.id} is already taken")
            return updateRecipe(
                recipeId = existing.id,
                title = title,
                description = description,
                instructions = instructions,
                visibility = visibility.removePrefix("CONTENT_VISIBILITY_").takeIf { it == PUBLIC }.orEmpty(),
                servingsCount = servingsCount,
                ingredients = ingredients,
                authContext = authContext,
                tags = tags,
            )
        }
        // Удалённый или закрытый оригинал не мешает сохранить копию, просто без ссылки.
        val origin = originId?.takeIf { isReadable(it, authContext) }?.let { recipeRepository.findById(it).orElse(null) }
        require(title.isNotBlank()) { "Recipe title must not be blank" }
        require(servingsCount > 0) { "servingsCount must be greater than zero" }

        val authorType = if (authContext.hasRole(AuthContext.ROLE_COACH)) "COACH" else "USER"
        val cleanVisibility = visibility.removePrefix("CONTENT_VISIBILITY_").ifBlank { "PRIVATE" }

        val recipe =
            RecipeEntity(
                id = recipeId ?: UUID.randomUUID(),
                authorType = authorType,
                authorId = currentUserId,
                originRecipe = origin,
                title = RecipePublicationRules.cleanTitle(title),
                description = description,
                instructions = instructions,
                visibility = cleanVisibility,
                servingsCount = servingsCount,
                createdAt = Instant.now(),
                updatedAt = Instant.now(),
                tags = tags.toMutableSet(),
            )

        applyIngredientsAndCalculateNutrition(recipe, ingredients)
        if (ingredients.isEmpty() && origin != null) {
            // Пищевую ценность рецепта без состава взять неоткуда, кроме оригинала.
            recipe.totalWeightG = origin.totalWeightG
            recipe.caloriesPer100g = origin.caloriesPer100g
            recipe.proteinsPer100g = origin.proteinsPer100g
            recipe.fatsPer100g = origin.fatsPer100g
            recipe.carbsPer100g = origin.carbsPer100g
        }
        applyPublicationRules(recipe, wasPublic = false, authContext)
        val saved = recipeRepository.save(recipe)
        if (origin != null) {
            cardMarks.countCopy(MarkedCard.RECIPE, origin.id, currentUserId)
            copyPhoto(from = origin, to = saved)
        }
        logger.info("Created recipe id={} title='{}' by user={}", saved.id, saved.title, currentUserId)
        return saved
    }

    @Transactional
    fun updateRecipe(
        recipeId: UUID,
        title: String,
        description: String?,
        instructions: String?,
        visibility: String,
        servingsCount: Int,
        ingredients: List<RecipeIngredientProto>,
        authContext: AuthContext,
        overrideNutrition: Boolean = false,
        caloriesPer100g: Double = 0.0,
        proteinsPer100g: Double = 0.0,
        fatsPer100g: Double = 0.0,
        carbsPer100g: Double = 0.0,
        tags: Set<String>? = null,
    ): RecipeEntity {
        val recipe =
            recipeRepository.findWithIngredientsById(recipeId)
                ?: throw NoSuchElementException("Recipe with id $recipeId not found")

        checkWriteAccess(recipe, authContext)
        require(title.isNotBlank()) { "Recipe title must not be blank" }
        require(servingsCount > 0) { "servingsCount must be greater than zero" }
        if (overrideNutrition) {
            require(caloriesPer100g >= 0.0 && proteinsPer100g >= 0.0 && fatsPer100g >= 0.0 && carbsPer100g >= 0.0) {
                "Nutrition values per 100g must be non-negative"
            }
        }

        val previousWeightG = recipe.totalWeightG
        val wasPublic = recipe.visibility == PUBLIC
        Hibernate.initialize(recipe.tags)
        val before = contentOf(recipe)
        recipe.title = RecipePublicationRules.cleanTitle(title)
        recipe.description = description
        recipe.instructions = instructions
        recipe.visibility = visibility.removePrefix("CONTENT_VISIBILITY_").ifBlank { recipe.visibility }
        recipe.servingsCount = servingsCount
        recipe.updatedAt = Instant.now()
        if (tags == null) {
            Hibernate.initialize(recipe.tags)
        } else {
            recipe.tags.retainAll(tags)
            recipe.tags.addAll(tags)
        }

        recipe.ingredients.clear()
        applyIngredientsAndCalculateNutrition(recipe, ingredients)

        if (overrideNutrition) {
            if (ingredients.isEmpty()) {
                recipe.totalWeightG =
                    if (previousWeightG > BigDecimal.ZERO) previousWeightG else BigDecimal("100.00")
            }
            recipe.caloriesPer100g = BigDecimal.valueOf(caloriesPer100g).setScale(2, RoundingMode.HALF_UP)
            recipe.proteinsPer100g = BigDecimal.valueOf(proteinsPer100g).setScale(2, RoundingMode.HALF_UP)
            recipe.fatsPer100g = BigDecimal.valueOf(fatsPer100g).setScale(2, RoundingMode.HALF_UP)
            recipe.carbsPer100g = BigDecimal.valueOf(carbsPer100g).setScale(2, RoundingMode.HALF_UP)
        }

        // Изменённый автором рецепт снимается с публикации: другие видят только то, что он опубликовал.
        if (wasPublic && !authContext.isAdmin && contentOf(recipe) != before) {
            recipe.visibility = PRIVATE
        }
        applyPublicationRules(recipe, wasPublic, authContext)
        val updated = recipeRepository.save(recipe)
        logger.info("Updated recipe id={} title='{}' overrideNutrition={}", updated.id, updated.title, overrideNutrition)
        return updated
    }

    @Transactional
    fun deleteRecipe(
        recipeId: UUID,
        authContext: AuthContext,
    ): Boolean {
        val recipe =
            recipeRepository.findById(recipeId).orElseThrow {
                NoSuchElementException("Recipe with id $recipeId not found")
            }
        checkWriteAccess(recipe, authContext)

        recipeRepository.delete(recipe)
        logger.info("Deleted recipe id={}", recipeId)
        return true
    }

    /**
     * Автор, чьё согласие нужно на копирование. Для своих и системных рецептов, а также при выданном
     * доступе (например, тренером) согласие не требуется.
     */
    @Transactional(readOnly = true)
    fun authorRequiringCopyConsent(
        recipeId: UUID,
        authContext: AuthContext,
    ): String? {
        val currentUserId = checkNotNull(authContext.userId) { "Authentication required to fork recipe" }
        val recipe =
            recipeRepository.findById(recipeId).orElseThrow {
                NoSuchElementException("Origin recipe with id $recipeId not found")
            }
        checkReadAccess(recipe, authContext)
        val authorId = recipe.authorId?.takeIf { it.isNotBlank() }
        return when {
            authorId == null || authorId == currentUserId || authContext.isAdmin -> null
            recipe.authorType.equals("SYSTEM", ignoreCase = true) -> null
            coachingAccessService.hasActiveAccessGrant(currentUserId, "RECIPE", recipe.id) -> null
            else -> authorId
        }
    }

    @Transactional
    fun forkRecipe(
        originRecipeId: UUID,
        newTitle: String?,
        authContext: AuthContext,
    ): RecipeEntity {
        val currentUserId = checkNotNull(authContext.userId) { "Authentication required to fork recipe" }
        val origin =
            recipeRepository.findWithIngredientsById(originRecipeId)
                ?: throw NoSuchElementException("Origin recipe with id $originRecipeId not found")

        checkReadAccess(origin, authContext)

        val forkTitle = if (!newTitle.isNullOrBlank()) newTitle else "${origin.title} (Копия)"
        val authorType = if (authContext.hasRole(AuthContext.ROLE_COACH)) "COACH" else "USER"

        val forked =
            RecipeEntity(
                id = UUID.randomUUID(),
                authorType = authorType,
                authorId = currentUserId,
                originRecipe = origin,
                title = forkTitle,
                description = origin.description,
                instructions = origin.instructions,
                visibility = "PRIVATE",
                servingsCount = origin.servingsCount,
                totalWeightG = origin.totalWeightG,
                caloriesPer100g = origin.caloriesPer100g,
                proteinsPer100g = origin.proteinsPer100g,
                fatsPer100g = origin.fatsPer100g,
                carbsPer100g = origin.carbsPer100g,
                createdAt = Instant.now(),
                updatedAt = Instant.now(),
                tags = origin.tags.toMutableSet(),
            )

        origin.ingredients.forEach { item ->
            val forkedItem =
                RecipeIngredientEntity(
                    id = UUID.randomUUID(),
                    recipe = forked,
                    productId = item.productId,
                    productNameSnapshot = item.productNameSnapshot,
                    weightGrams = item.weightGrams,
                    caloriesPer100g = item.caloriesPer100g,
                    proteinsPer100g = item.proteinsPer100g,
                    fatsPer100g = item.fatsPer100g,
                    carbsPer100g = item.carbsPer100g,
                )
            forked.ingredients.add(forkedItem)
        }

        val saved = recipeRepository.save(forked)
        cardMarks.countCopy(MarkedCard.RECIPE, origin.id, currentUserId)
        copyPhoto(from = origin, to = saved)
        logger.info("Forked recipe originId={} to newId={} for user={}", originRecipeId, saved.id, currentUserId)
        return saved
    }

    @Transactional
    fun publishRecipe(
        recipeId: UUID,
        visibility: String,
        authContext: AuthContext,
    ): RecipeEntity {
        val recipe =
            recipeRepository.findWithIngredientsById(recipeId)
                ?: throw NoSuchElementException("Recipe with id $recipeId not found")
        checkWriteAccess(recipe, authContext)

        val cleanVis = visibility.removePrefix("CONTENT_VISIBILITY_").ifBlank { "PUBLIC" }
        val wasPublic = recipe.visibility == PUBLIC
        recipe.visibility = cleanVis
        applyPublicationRules(recipe, wasPublic, authContext)
        recipe.updatedAt = Instant.now()
        Hibernate.initialize(recipe.tags)
        val saved = recipeRepository.save(recipe)
        logger.info("Published recipe id={} with visibility={}", saved.id, cleanVis)
        return saved
    }

    /** Curators are trusted; private recipes are the author's own business. */
    private fun applyPublicationRules(
        recipe: RecipeEntity,
        wasPublic: Boolean,
        authContext: AuthContext,
    ) {
        if (authContext.isAdmin || recipe.visibility != PUBLIC) return
        RecipePublicationRules.requirePublishable(recipe)
        if (wasPublic) return
        val author = recipe.authorId ?: return
        if (!trustedAuthors.existsByUserIdAndState(author, TrustedState.APPROVED.name) &&
            recipeRepository.countByAuthorIdAndVisibilityAndIdNot(author, PUBLIC, recipe.id) >=
            RecipePublicationRules.UNTRUSTED_LIMIT
        ) {
            throw PublicationLimitException(
                "Опубликовано ${RecipePublicationRules.UNTRUSTED_LIMIT} рецептов — это предел обычного профиля. " +
                    "Отправьте заявку на доверенный профиль в разделе «Мои публикации»",
            )
        }
        val now = Instant.now()
        val recent = recipeRepository.countByAuthorIdAndPublishedAtAfter(author, now.minus(1, ChronoUnit.DAYS))
        if (recent >= RecipePublicationRules.DAILY_LIMIT) {
            throw PublicationLimitException(
                "За сутки можно опубликовать не больше ${RecipePublicationRules.DAILY_LIMIT} рецептов. Попробуйте позже",
            )
        }
        recipe.publishedAt = now
    }

    /** A null image removes the photo. */
    @Transactional
    fun setRecipeImage(
        recipeId: UUID,
        image: SanitizedImage?,
        authContext: AuthContext,
    ): RecipeEntity {
        val recipe =
            recipeRepository.findWithIngredientsById(recipeId)
                ?: throw NoSuchElementException("Recipe with id $recipeId not found")
        checkWriteAccess(recipe, authContext)
        // Новое или удалённое фото — тоже изменение рецепта: он снимается с публикации.
        if (!authContext.isAdmin && recipe.visibility == PUBLIC && recipe.imageId != image?.id) {
            recipe.visibility = PRIVATE
        }
        if (image == null) {
            recipeImages.findById(recipeId).ifPresent { recipeImages.delete(it) }
            recipe.imageId = null
        } else if (recipe.imageId != image.id) {
            storeImage(recipeId, image.content)
            recipe.imageId = image.id
        }
        recipe.updatedAt = Instant.now()
        Hibernate.initialize(recipe.tags)
        return recipeRepository.save(recipe)
    }

    /** A photo is served only when the caller may read a recipe that carries it. */
    @Transactional(readOnly = true)
    fun getRecipeImage(
        imageId: UUID,
        authContext: AuthContext,
    ): ByteArray {
        val readable =
            recipeRepository.findByImageId(imageId).firstOrNull { recipe ->
                runCatching { checkReadAccess(recipe, authContext) }.isSuccess
            } ?: throw NoSuchElementException("Image $imageId not found")
        return recipeImages
            .findById(readable.id)
            .orElseThrow { NoSuchElementException("Image $imageId not found") }
            .content
    }

    @Transactional(readOnly = true)
    fun isReadable(
        recipeId: UUID,
        authContext: AuthContext,
    ): Boolean {
        val recipe = recipeRepository.findById(recipeId).orElse(null) ?: return false
        return runCatching { checkReadAccess(recipe, authContext) }.isSuccess
    }

    /** Всё, что заполняет автор, кроме фото и статуса. */
    private fun contentOf(recipe: RecipeEntity): List<Any?> =
        listOf(
            recipe.title,
            recipe.description.orEmpty(),
            recipe.instructions.orEmpty(),
            recipe.servingsCount,
            recipe.tags.sorted(),
            recipe.ingredients
                .map { item ->
                    listOf(
                        item.productId,
                        item.productNameSnapshot,
                        item.weightGrams.scaled(),
                        item.caloriesPer100g?.scaled(),
                        item.proteinsPer100g?.scaled(),
                        item.fatsPer100g?.scaled(),
                        item.carbsPer100g?.scaled(),
                    ).toString()
                }.sorted(),
            recipe.caloriesPer100g.scaled(),
            recipe.proteinsPer100g.scaled(),
            recipe.fatsPer100g.scaled(),
            recipe.carbsPer100g.scaled(),
        )

    private fun BigDecimal.scaled(): BigDecimal = setScale(2, RoundingMode.HALF_UP)

    private fun copyPhoto(
        from: RecipeEntity,
        to: RecipeEntity,
    ) {
        recipeImages.findById(from.id).ifPresent { photo ->
            storeImage(to.id, photo.content)
            to.imageId = from.imageId
        }
    }

    private fun storeImage(
        recipeId: UUID,
        content: ByteArray,
    ) {
        val stored = recipeImages.findById(recipeId).orElse(null)
        if (stored == null) {
            recipeImages.save(RecipeImageEntity(recipeId = recipeId, content = content))
        } else {
            stored.content = content
            stored.updatedAt = Instant.now()
        }
    }

    private fun checkReadAccess(
        recipe: RecipeEntity,
        authContext: AuthContext,
    ) {
        if (recipe.visibility.equals("PUBLIC", ignoreCase = true)) return
        val currentUserId = authContext.userId
        if (currentUserId != null && recipe.authorId == currentUserId) return
        if (authContext.isAdmin) return
        if (currentUserId != null && coachingAccessService.hasActiveAccessGrant(currentUserId, "RECIPE", recipe.id)) return

        throw SecurityException("Access denied to recipe ${recipe.id}")
    }

    private fun checkWriteAccess(
        recipe: RecipeEntity,
        authContext: AuthContext,
    ) {
        val currentUserId = checkNotNull(authContext.userId) { "Authentication required to modify recipe" }
        if (recipe.authorId == currentUserId || authContext.isAdmin) return
        throw SecurityException("Only recipe author or admin can modify this recipe")
    }

    private fun applyIngredientsAndCalculateNutrition(
        recipe: RecipeEntity,
        ingredients: List<RecipeIngredientProto>,
    ) {
        var totalWeight = BigDecimal.ZERO
        var totalCalories = BigDecimal.ZERO
        var totalProteins = BigDecimal.ZERO
        var totalFats = BigDecimal.ZERO
        var totalCarbs = BigDecimal.ZERO

        ingredients.forEach { dto ->
            val weight = BigDecimal.valueOf(dto.weightGrams).coerceAtLeast(BigDecimal.ZERO)
            val cal100 = BigDecimal.valueOf(dto.caloriesPer100G).coerceAtLeast(BigDecimal.ZERO)
            val prot100 = BigDecimal.valueOf(dto.proteinsPer100G).coerceAtLeast(BigDecimal.ZERO)
            val fat100 = BigDecimal.valueOf(dto.fatsPer100G).coerceAtLeast(BigDecimal.ZERO)
            val carb100 = BigDecimal.valueOf(dto.carbsPer100G).coerceAtLeast(BigDecimal.ZERO)

            totalWeight = totalWeight.add(weight)

            val factor = weight.divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)
            totalCalories = totalCalories.add(cal100.multiply(factor))
            totalProteins = totalProteins.add(prot100.multiply(factor))
            totalFats = totalFats.add(fat100.multiply(factor))
            totalCarbs = totalCarbs.add(carb100.multiply(factor))

            val prodId = if (dto.productId.isNotBlank()) UUID.fromString(dto.productId) else null
            val item =
                RecipeIngredientEntity(
                    id = if (dto.id.isNotBlank()) UUID.fromString(dto.id) else UUID.randomUUID(),
                    recipe = recipe,
                    productId = prodId,
                    productNameSnapshot = dto.productNameSnapshot.ifBlank { "Ингредиент" },
                    weightGrams = weight.setScale(2, RoundingMode.HALF_UP),
                    caloriesPer100g = cal100.setScale(2, RoundingMode.HALF_UP),
                    proteinsPer100g = prot100.setScale(2, RoundingMode.HALF_UP),
                    fatsPer100g = fat100.setScale(2, RoundingMode.HALF_UP),
                    carbsPer100g = carb100.setScale(2, RoundingMode.HALF_UP),
                )
            recipe.ingredients.add(item)
        }

        recipe.totalWeightG = totalWeight.setScale(2, RoundingMode.HALF_UP)
        if (totalWeight > BigDecimal.ZERO) {
            val per100Factor = BigDecimal.valueOf(100).divide(totalWeight, 6, RoundingMode.HALF_UP)
            recipe.caloriesPer100g = totalCalories.multiply(per100Factor).setScale(2, RoundingMode.HALF_UP)
            recipe.proteinsPer100g = totalProteins.multiply(per100Factor).setScale(2, RoundingMode.HALF_UP)
            recipe.fatsPer100g = totalFats.multiply(per100Factor).setScale(2, RoundingMode.HALF_UP)
            recipe.carbsPer100g = totalCarbs.multiply(per100Factor).setScale(2, RoundingMode.HALF_UP)
        } else {
            recipe.caloriesPer100g = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
            recipe.proteinsPer100g = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
            recipe.fatsPer100g = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
            recipe.carbsPer100g = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        }
    }
}
