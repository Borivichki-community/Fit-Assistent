package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.presentation.formatters.DateFormatter
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.calculator.ProductPriceCalculator
import dev.andre.nutritionist.domain.calculator.RecipeNutritionCalculator
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.DRAFT_CARD_ID
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.repository.PhotoRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeRepository
import dev.andre.nutritionist.domain.usecase.LogRecipeToDiaryUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

import dev.andre.nutritionist.domain.usecase.PlaceFoodInMealPlansUseCase
import dev.andre.nutritionist.domain.usecase.PlannedFood
import dev.andre.nutritionist.domain.usecase.PlannedFoodSource
import dev.andre.nutritionist.domain.usecase.ReplaceWithOwnCopyUseCase
import dev.andre.nutritionist.presentation.model.loadDetailPlanPicker

class RecipeDetailCommandsFlowHandler(
    private val recipeCatalogRepository: RecipeCatalogRepository,
    private val recipeRepository: RecipeRepository,
    private val catalogRepository: CatalogRepository,
    private val diaryRepository: DiaryRepository,
    private val profileRepository: ProfileRepository,
    private val logRecipeToDiaryUseCase: LogRecipeToDiaryUseCase,
    private val userIdProvider: UserIdProvider,
    private val dispatchers: CoroutineDispatchers,
    private val nowProvider: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
    private val placeFoodInMealPlans: PlaceFoodInMealPlansUseCase? = null,
    private val replaceWithOwnCopy: ReplaceWithOwnCopyUseCase? = null,
    private val photoRepository: PhotoRepository? = null,
    /** Тренер правит запись клиента: меняется только запись, карточка рецепта тренеру не создаётся. */
    private val writeTarget: dev.andre.nutritionist.domain.coaching.DiaryWriteTarget? = null,
) : CommandsFlowHandler<RecipeDetailCommand, RecipeDetailEvent> {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun handle(commands: Flow<RecipeDetailCommand>): Flow<RecipeDetailEvent> = channelFlow {
        val actionChannel = Channel<RecipeDetailCommand>(Channel.UNLIMITED)

        launch {
            commands.collect { actionChannel.send(it) }
            actionChannel.close()
        }

        launch {
            actionChannel.receiveAsFlow()
                .flatMapMerge { cmd ->
                    when (cmd) {
                        is RecipeDetailCommand.Load -> executeLoad(cmd)
                        RecipeDetailCommand.LoadPlans -> flow {
                            emit(RecipeDetailEvent.Internal.PlansLoaded(loadDetailPlanPicker(placeFoodInMealPlans, userIdProvider.getUserId())))
                        }
                        is RecipeDetailCommand.ResolveIngredientPrice -> executeResolvePrice(cmd.productId)
                        is RecipeDetailCommand.ToggleFavorite -> executeToggleFavorite(cmd.recipe)
                        is RecipeDetailCommand.ForkToMine -> executeForkToMine(cmd)
                        is RecipeDetailCommand.Save -> executeSave(cmd)
                        is RecipeDetailCommand.Publish -> executePublish(cmd)
                        is RecipeDetailCommand.Unpublish -> executeUnpublish(cmd)
                        is RecipeDetailCommand.AddToDiary -> executeAddToDiary(cmd)
                        is RecipeDetailCommand.DeleteFromDiary -> executeDeleteFromDiary(cmd)
                    }
                }
                .collect { send(it) }
        }
    }.flowOn(dispatchers.io)

    private fun executeLoad(cmd: RecipeDetailCommand.Load): Flow<RecipeDetailEvent> = flow {
        val currentUserId = userIdProvider.getUserId()
        val profile = currentUserId?.let { profileRepository.observeProfile(it).firstOrNull() }
        val profileGoal = profile?.nutritionGoal
        val regionId = profile?.regionId
        val dailyTarget = profileGoal?.targetCalories ?: 2000
        val mealRecord = cmd.mealRecordId?.let { diaryRepository.getEntryById(it) }

        val requestedId = cmd.recipeId
        val mine = if (requestedId != null && currentUserId != null) {
            recipeCatalogRepository.observeMyRecipes().firstOrNull().orEmpty().filter { it.authorId == currentUserId }
        } else {
            emptyList()
        }
        val myCopy = mine.firstOrNull { it.originRecipeId == requestedId }
        // Из планов и избранного открывается своя версия чужого рецепта; запись дневника показывает то, что в
        // ней лежит, а своя публикация открывается сама: её копия доступна по кнопке.
        val personalCopy = myCopy?.takeIf {
            cmd.isEditable && cmd.mealRecordId == null && mine.none { own -> own.id == requestedId }
        }
        val targetId = personalCopy?.id ?: requestedId
        if (targetId == null) {
            emit(
                RecipeDetailEvent.Internal.Loaded(
                    recipe = null,
                    mealRecord = mealRecord,
                    ingredientUnitPrices = emptyMap(),
                    currentUserId = currentUserId,
                    isFavorite = false,
                    dailyTargetCalories = dailyTarget,
                    dailyGoal = profileGoal,
                ),
            )
            return@flow
        }

        val savedSnapshot = recipeRepository.getSavedRecipeById(targetId)
        // Рецепт, уже лежащий на устройстве, открывается сразу: молчащий сервер его не задерживает.
        val remoteResult = if (savedSnapshot != null || mealRecord != null) {
            withTimeoutOrNull(LOCAL_FIRST_MILLIS) { recipeCatalogRepository.getRecipeById(targetId) }
                ?: Result.failure(DomainError.NetworkUnavailable("The server has not answered yet"))
        } else {
            recipeCatalogRepository.getRecipeById(targetId)
        }

        val resolvedRecipe = remoteResult.fold(
            onSuccess = { remote ->
                val merged = if (savedSnapshot != null) {
                    remote.copy(
                        cookingTimeMinutes = remote.cookingTimeMinutes.takeIf { it > 0 }
                            ?: savedSnapshot.cookingTimeMinutes,
                        estimatedCost = if (remote.estimatedCost.amountMinor > 0L) {
                            remote.estimatedCost
                        } else {
                            savedSnapshot.estimatedCost
                        },
                        mealType = savedSnapshot.mealType,
                    )
                } else {
                    remote
                }
                if (savedSnapshot != null) {
                    recipeRepository.saveRecipe(merged)
                }
                merged
            },
            onFailure = { err ->
                if (err is CancellationException) throw err
                savedSnapshot
            },
        )

        if (resolvedRecipe == null && mealRecord == null) {
            val err = remoteResult.exceptionOrNull() ?: NoSuchElementException("Рецепт не найден")
            emit(RecipeDetailEvent.Internal.LoadFailed(err))
            return@flow
        }

        val productIds = resolvedRecipe?.ingredients?.mapNotNull { it.productId }?.distinct().orEmpty()
        val priceItemMap: Map<ProductId, Price> = if (productIds.isNotEmpty()) {
            // Цены ингредиентов необязательны для показа рецепта: дольше пары секунд их не ждут.
            withTimeoutOrNull(LOCAL_FIRST_MILLIS) {
                catalogRepository.getAveragePriceItems(productIds, regionId = regionId)
                    .getOrElse { err ->
                        if (err is CancellationException) throw err
                        emptyMap()
                    }
            } ?: emptyMap()
        } else {
            emptyMap()
        }
        val priceMap: Map<ProductId, Money> = priceItemMap.mapValues { (_, price) -> price.amount }

        val shownRecord = mealRecord?.let { withRecipeNutrition(it, resolvedRecipe) }
        emit(
            RecipeDetailEvent.Internal.Loaded(
                recipe = resolvedRecipe,
                mealRecord = shownRecord,
                ingredientUnitPrices = priceMap,
                currentUserId = currentUserId,
                isFavorite = savedSnapshot != null,
                dailyTargetCalories = dailyTarget,
                dailyGoal = profileGoal,
                ingredientPrices = priceItemMap,
                copyId = RecipeId.generate(),
                ownCopyId = myCopy?.id?.takeIf { it != targetId },
            ),
        )
    }

    /** Блюдо, попавшее в дневник без КБЖУ, получает их, как только они появились у рецепта. */
    private suspend fun withRecipeNutrition(record: MealRecord, recipe: Recipe?): MealRecord {
        if (recipe == null || record.sourceId != recipe.id.raw || record.nutrition != NutritionFacts.ZERO) return record
        val per100g = recipe.nutrition.takeIf { it != NutritionFacts.ZERO }
            ?: RecipeNutritionCalculator.calculatePer100g(recipe.ingredients)
        if (per100g.calories <= 0.0) return record
        val repaired = record.copy(nutrition = RecipeNutritionCalculator.calculatePortion(per100g, record.weightGrams))
        return diaryRepository.updateEntry(repaired)
            .onFailure { if (it is CancellationException) throw it }
            .getOrDefault(record)
    }

    private fun executeResolvePrice(productId: ProductId): Flow<RecipeDetailEvent> = flow {
        val regionId = userIdProvider.getUserId()
            ?.let { profileRepository.observeProfile(it).firstOrNull() }
            ?.regionId
        val price = catalogRepository.getAveragePriceItems(listOf(productId), regionId = regionId)
            .getOrElse { err ->
                if (err is CancellationException) throw err
                emptyMap()
            }[productId] ?: return@flow
        emit(
            RecipeDetailEvent.Internal.IngredientPriceResolved(
                productId = productId,
                unitPrice = price.amount,
                price = price,
            ),
        )
    }

    private fun executeToggleFavorite(recipe: Recipe): Flow<RecipeDetailEvent> = flow {
        recipeRepository.toggleFavoriteRecipe(recipe)
            .onSuccess { isFav -> emit(RecipeDetailEvent.Internal.FavoriteToggled(isFav)) }
            .onFailure { err ->
                if (err is CancellationException) throw err
                emit(RecipeDetailEvent.Internal.ActionFailed(err))
            }
    }

    private fun executeForkToMine(cmd: RecipeDetailCommand.ForkToMine): Flow<RecipeDetailEvent> = flow {
        val forked = recipeCatalogRepository.forkRecipe(cmd.originId, cmd.newTitle).recoverCatching { err ->
            val copy = cmd.localCopy
            if (err !is DomainError.NetworkUnavailable || copy == null) throw err
            // Без связи копия создаётся на устройстве и уйдёт на сервер позже.
            recipeCatalogRepository.saveRecipe(copy, create = true).getOrThrow()
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            emit(RecipeDetailEvent.Internal.ActionFailed(err))
            return@flow
        }
        replaceOrigin(cmd.originId, forked)?.let { emit(RecipeDetailEvent.Internal.ActionFailed(it)) }
        recipeRepository.saveRecipe(forked)
        emit(RecipeDetailEvent.Internal.Forked(forked))
    }

    /** Возвращает ошибку замены; сама копия к этому моменту уже сохранена. */
    private suspend fun replaceOrigin(originId: RecipeId, copy: Recipe): Throwable? {
        val user = userIdProvider.getUserId() ?: return null
        return replaceWithOwnCopy?.recipe(originId, copy, user)?.exceptionOrNull()
    }

    private fun executeSave(command: RecipeDetailCommand.Save): Flow<RecipeDetailEvent> = flow {
        val clientRecord = writeTarget?.current?.value?.editing
            ?.takeIf { it.id == command.originalMealRecord?.id }
        val cmd = if (clientRecord == null) {
            command
        } else {
            val sourceId = clientRecord.sourceId?.takeIf { it.isNotBlank() }
            command.copy(
                isCreateMode = false,
                recipe = sourceId?.let { command.recipe.copy(id = RecipeId(it)) } ?: command.recipe,
                persistDraft = false,
                copiedFrom = null,
                isFavorite = false,
                placement = null,
            )
        }
        val isCreated = cmd.persistDraft && (cmd.isCreateMode || cmd.copiedFrom != null)
        val targetToSave: Recipe = if (cmd.isCreateMode) {
            cmd.recipe.copy(id = RecipeId(""), version = 0L, visibility = ContentVisibility.PRIVATE)
        } else {
            cmd.recipe
        }

        val result = if (cmd.persistDraft) recipeCatalogRepository.saveRecipe(targetToSave, create = isCreated)
        else Result.success(targetToSave)
        val saved = result
            .getOrElse { err ->
                if (err is CancellationException) throw err
                emit(RecipeDetailEvent.Internal.ActionFailed(err))
                return@flow
            }
            .copy(
                cookingTimeMinutes = cmd.recipe.cookingTimeMinutes,
                mealType = cmd.recipe.mealType,
                estimatedCost = if (cmd.recipe.estimatedCost.amountMinor > 0L) {
                    cmd.recipe.estimatedCost
                } else {
                    targetToSave.estimatedCost
                },
            )

        if (cmd.copiedFrom != null) {
            replaceOrigin(cmd.copiedFrom, saved)?.let { emit(RecipeDetailEvent.Internal.ActionFailed(it)) }
        }
        // Свой новый рецепт должен находиться и без связи, поэтому попадает в «Избранное».
        val isNewCard = isCreated && cmd.copiedFrom == null && cmd.placement == null &&
            cmd.originalMealRecord == null
        if (cmd.isFavorite || isNewCard) {
            recipeRepository.saveRecipe(saved)
        }
        // С новой карточки сразу уходят в план: выбранное на ней фото переезжает к рецепту здесь.
        if (isCreated && cmd.isCreateMode && cmd.placement != null) takeDraftPhoto(saved.id)
        // Фото, выбранное до появления рецепта на сервере, уходит сразу после него.
        if (isCreated) photoRepository?.sendNewCardPhotos()

        var updatedRecord: MealRecord? = null
        if (cmd.originalMealRecord != null) {
            val totalWeight = if (saved.totalWeightGrams > 0.0) {
                saved.totalWeightGrams
            } else {
                RecipeNutritionCalculator.calculateSummary(saved.ingredients).totalWeightGrams
            }
            val portionNutrition = RecipeNutritionCalculator.calculatePortion(
                nutritionPer100g = saved.nutrition,
                weightGrams = cmd.portionGrams,
            )
            val portionCost = RecipeNutritionCalculator.calculatePortionCost(
                totalCost = saved.estimatedCost,
                totalWeightGrams = totalWeight,
                portionWeightGrams = cmd.portionGrams,
            ) ?: cmd.originalMealRecord.cost

            val updatedEntry = cmd.originalMealRecord.copy(
                sourceId = saved.id.raw.ifBlank { cmd.originalMealRecord.sourceId },
                nameSnapshot = saved.title,
                weightGrams = cmd.portionGrams,
                nutrition = portionNutrition,
                cost = portionCost,
            )
            diaryRepository.updateEntry(updatedEntry)
                .onSuccess { updatedRecord = it }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    emit(RecipeDetailEvent.Internal.ActionFailed(err))
                    return@flow
                }
        }

        val placement = cmd.placement
        if (placement != null) {
            val user = userIdProvider.getUserId()
            val place = placeFoodInMealPlans
            val result = if (user != null && place != null) {
                place(
                    userId = user,
                    food = PlannedFood(
                        source = PlannedFoodSource.Recipe(saved.id),
                        name = saved.title,
                        grams = cmd.portionGrams,
                        nutrition = RecipeNutritionCalculator.calculatePortion(saved.nutrition, cmd.portionGrams),
                        cost = RecipeNutritionCalculator.calculatePortionCost(
                            totalCost = saved.estimatedCost,
                            totalWeightGrams = saved.totalWeightGrams,
                            portionWeightGrams = cmd.portionGrams,
                        ),
                    ),
                    placement = placement,
                )
            } else {
                Result.failure(IllegalStateException("Meal plans are unavailable"))
            }
            if (cmd.persistDraft) {
                emit(RecipeDetailEvent.Internal.Saved(saved, updatedRecord, cmd.copiedFrom))
            }
            result.fold(
                onSuccess = { emit(RecipeDetailEvent.Internal.AddedToPlans) },
                onFailure = { emit(RecipeDetailEvent.Internal.ActionFailed(it)) },
            )
        } else {
            emit(RecipeDetailEvent.Internal.Saved(saved, updatedRecord, cmd.copiedFrom))
        }
    }

    private suspend fun takeDraftPhoto(id: RecipeId) {
        photoRepository?.movePendingCardPhoto(
            PhotoTarget.OfRecipe(RecipeId(DRAFT_CARD_ID)),
            PhotoTarget.OfRecipe(id),
        )
    }

    private fun executePublish(cmd: RecipeDetailCommand.Publish): Flow<RecipeDetailEvent> = flow {
        val prepared = if (!cmd.isOwnedByUser && cmd.recipe.id.raw.isNotBlank()) {
            val forked = recipeCatalogRepository.forkRecipe(cmd.recipe.id, cmd.recipe.title)
                .getOrElse { err ->
                    if (err is CancellationException) throw err
                    emit(RecipeDetailEvent.Internal.ActionFailed(err))
                    return@flow
                }
            cmd.recipe.copy(
                id = forked.id,
                authorId = forked.authorId,
                authorType = forked.authorType,
                originRecipeId = forked.originRecipeId,
                visibility = ContentVisibility.PUBLIC,
                version = forked.version,
            )
        } else {
            cmd.recipe.copy(visibility = ContentVisibility.PUBLIC)
        }

        val saved = recipeCatalogRepository.saveRecipe(prepared, create = prepared.id.raw.isBlank())
            .getOrElse { err ->
                if (err is CancellationException) throw err
                emit(RecipeDetailEvent.Internal.ActionFailed(err))
                return@flow
            }

        // Рецепт должен дойти до сервера раньше фото и публикации.
        val renamed = userIdProvider.getUserId()
            ?.let { recipeCatalogRepository.syncPendingRecipes(it).getOrNull() }
            .orEmpty()
        renamed.forEach { (from, to) ->
            photoRepository?.movePendingCardPhoto(PhotoTarget.OfRecipe(from), PhotoTarget.OfRecipe(to))
        }
        // Фото, отправленное после публикации, сняло бы рецепт с неё.
        photoRepository?.syncPendingCardPhotos()
        val published = recipeCatalogRepository.publishRecipe(renamed[saved.id] ?: saved.id, ContentVisibility.PUBLIC)
            .getOrElse { err ->
                if (err is CancellationException) throw err
                emit(RecipeDetailEvent.Internal.ActionFailed(err))
                return@flow
            }
            .copy(
                cookingTimeMinutes = cmd.recipe.cookingTimeMinutes,
                mealType = cmd.recipe.mealType,
                estimatedCost = if (cmd.recipe.estimatedCost.amountMinor > 0L) {
                    cmd.recipe.estimatedCost
                } else {
                    saved.estimatedCost
                },
            )

        if (cmd.isFavorite) {
            recipeRepository.saveRecipe(published)
        }

        emit(RecipeDetailEvent.Internal.Published(published, nextCopyId = RecipeId.generate()))
    }

    private fun executeUnpublish(cmd: RecipeDetailCommand.Unpublish): Flow<RecipeDetailEvent> = flow {
        recipeCatalogRepository.publishRecipe(cmd.recipeId, ContentVisibility.PRIVATE)
            .onSuccess { emit(RecipeDetailEvent.Internal.Unpublished(it)) }
            .onFailure { err ->
                if (err is CancellationException) throw err
                emit(RecipeDetailEvent.Internal.ActionFailed(err))
            }
    }

    private fun executeAddToDiary(cmd: RecipeDetailCommand.AddToDiary): Flow<RecipeDetailEvent> = flow {
        val recipe = if (cmd.recipe.id.raw.isBlank()) {
            recipeCatalogRepository.saveRecipe(cmd.recipe.copy(visibility = ContentVisibility.PRIVATE), create = true)
                .getOrElse { error ->
                    if (error is CancellationException) throw error
                    emit(RecipeDetailEvent.Internal.ActionFailed(error))
                    return@flow
                }
                .also {
                    takeDraftPhoto(it.id)
                    photoRepository?.sendNewCardPhotos()
                    emit(RecipeDetailEvent.Internal.Saved(recipe = it, updatedMealRecord = null))
                }
                // Сервер цену рецепта не хранит: для записи дневника берём посчитанную на экране.
                .let { saved -> if (saved.estimatedCost.amountMinor > 0L) saved else saved.copy(estimatedCost = cmd.recipe.estimatedCost) }
        } else {
            cmd.recipe
        }
        val dates = (listOf(cmd.dateEpochMs) + cmd.additionalDatesEpochMs).distinct()
        val saved = dates.map { dateEpochMs ->
            saveDiaryRecord(cmd.copy(recipe = recipe), dateEpochMs).getOrElse { error ->
                if (error is CancellationException) throw error
                emit(RecipeDetailEvent.Internal.ActionFailed(error))
                return@flow
            }
        }
        emit(RecipeDetailEvent.Internal.AddedToDiary(saved.last()))
    }

    private suspend fun saveDiaryRecord(
        cmd: RecipeDetailCommand.AddToDiary,
        dateEpochMs: Long,
    ): Result<MealRecord> {
        return logRecipeToDiaryUseCase(
            recipe = cmd.recipe,
            weightGrams = cmd.portionGrams,
            mealType = cmd.mealType,
            recordedAt = resolveRecordedAt(dateEpochMs),
        )
    }

    private fun executeDeleteFromDiary(cmd: RecipeDetailCommand.DeleteFromDiary): Flow<RecipeDetailEvent> = flow {
        diaryRepository.deleteEntry(cmd.mealRecordId)
            .onSuccess { emit(RecipeDetailEvent.Internal.DiaryEntryDeleted) }
            .onFailure { err ->
                if (err is CancellationException) throw err
                emit(RecipeDetailEvent.Internal.ActionFailed(err))
            }
    }

    private fun resolveRecordedAt(dateEpochMs: Long): Instant {
        val nowInstant = Instant.fromEpochMilliseconds(nowProvider())
        if (dateEpochMs <= 0L) return nowInstant
        val targetDate = Instant.fromEpochMilliseconds(dateEpochMs).toLocalDateTime(timeZone).date
        val nowDateTime = nowInstant.toLocalDateTime(timeZone)
        if (targetDate == nowDateTime.date) return nowInstant
        return DateFormatter.noonOfDay(dateEpochMs, timeZone)
    }

    companion object {
        /** Сколько открывающаяся карточка ждёт сервер, если её копия уже есть на устройстве. */
        private const val LOCAL_FIRST_MILLIS: Long = 2_000L
    }
}
