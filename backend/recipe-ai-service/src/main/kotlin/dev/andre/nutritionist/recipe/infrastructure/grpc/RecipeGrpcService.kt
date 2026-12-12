package dev.andre.nutritionist.recipe.infrastructure.grpc

import com.budgetntr.proto.recipe.v1.ActivatePurchaseRequest
import com.budgetntr.proto.recipe.v1.ActivatePurchaseResponse
import com.budgetntr.proto.recipe.v1.AddProgressPhotoRequest
import com.budgetntr.proto.recipe.v1.AddProgressPhotoResponse
import com.budgetntr.proto.recipe.v1.AssignMealPlanRequest
import com.budgetntr.proto.recipe.v1.AssignMealPlanResponse
import com.budgetntr.proto.recipe.v1.AuthorStatusResponse
import com.budgetntr.proto.recipe.v1.BlockedUsersResponse
import com.budgetntr.proto.recipe.v1.BuyMealPlanRequest
import com.budgetntr.proto.recipe.v1.BuyMealPlanResponse
import com.budgetntr.proto.recipe.v1.CancelMealPlanAssignmentRequest
import com.budgetntr.proto.recipe.v1.CancelMealPlanAssignmentResponse
import com.budgetntr.proto.recipe.v1.CardMarkKind
import com.budgetntr.proto.recipe.v1.CheckCoachAccessRequest
import com.budgetntr.proto.recipe.v1.CheckCoachAccessResponse
import com.budgetntr.proto.recipe.v1.CoachDayNote
import com.budgetntr.proto.recipe.v1.CoachSubscriptionProto
import com.budgetntr.proto.recipe.v1.CreateMealPlanRequest
import com.budgetntr.proto.recipe.v1.CreateMealPlanResponse
import com.budgetntr.proto.recipe.v1.CreateRecipeRequest
import com.budgetntr.proto.recipe.v1.CreateRecipeResponse
import com.budgetntr.proto.recipe.v1.DeleteExerciseRequest
import com.budgetntr.proto.recipe.v1.DeleteExerciseResponse
import com.budgetntr.proto.recipe.v1.DeleteMealPlanRequest
import com.budgetntr.proto.recipe.v1.DeleteMealPlanResponse
import com.budgetntr.proto.recipe.v1.DeleteProgressPhotoRequest
import com.budgetntr.proto.recipe.v1.DeleteProgressPhotoResponse
import com.budgetntr.proto.recipe.v1.DeleteRecipeRequest
import com.budgetntr.proto.recipe.v1.DeleteRecipeResponse
import com.budgetntr.proto.recipe.v1.EndCoachLinkRequest
import com.budgetntr.proto.recipe.v1.EndCoachLinkResponse
import com.budgetntr.proto.recipe.v1.ExerciseKind
import com.budgetntr.proto.recipe.v1.ExerciseResponse
import com.budgetntr.proto.recipe.v1.ForkRecipeRequest
import com.budgetntr.proto.recipe.v1.ForkRecipeResponse
import com.budgetntr.proto.recipe.v1.GenerateMealPlanRequest
import com.budgetntr.proto.recipe.v1.GenerateMealPlanResponse
import com.budgetntr.proto.recipe.v1.GenerateWeekMenuRequest
import com.budgetntr.proto.recipe.v1.GenerateWeekMenuResponse
import com.budgetntr.proto.recipe.v1.GetAuthorStatusRequest
import com.budgetntr.proto.recipe.v1.GetCoachSubscriptionRequest
import com.budgetntr.proto.recipe.v1.GetExerciseImageRequest
import com.budgetntr.proto.recipe.v1.GetExerciseRequest
import com.budgetntr.proto.recipe.v1.GetMealPlanRequest
import com.budgetntr.proto.recipe.v1.GetMealPlanResponse
import com.budgetntr.proto.recipe.v1.GetPaymentSettingsRequest
import com.budgetntr.proto.recipe.v1.GetProgressPhotoRequest
import com.budgetntr.proto.recipe.v1.GetProgressPhotoResponse
import com.budgetntr.proto.recipe.v1.GetRecipeImageRequest
import com.budgetntr.proto.recipe.v1.GetRecipeImageResponse
import com.budgetntr.proto.recipe.v1.GetRecipeRequest
import com.budgetntr.proto.recipe.v1.GetRecipeResponse
import com.budgetntr.proto.recipe.v1.GrantAccessRequest
import com.budgetntr.proto.recipe.v1.GrantAccessResponse
import com.budgetntr.proto.recipe.v1.InviteStudentRequest
import com.budgetntr.proto.recipe.v1.InviteStudentResponse
import com.budgetntr.proto.recipe.v1.ListBlockedUsersRequest
import com.budgetntr.proto.recipe.v1.ListCoachDayNotesRequest
import com.budgetntr.proto.recipe.v1.ListCoachDayNotesResponse
import com.budgetntr.proto.recipe.v1.ListCoachLinksRequest
import com.budgetntr.proto.recipe.v1.ListCoachLinksResponse
import com.budgetntr.proto.recipe.v1.ListCoachingEventsRequest
import com.budgetntr.proto.recipe.v1.ListCoachingEventsResponse
import com.budgetntr.proto.recipe.v1.ListMealPlanAssignmentsRequest
import com.budgetntr.proto.recipe.v1.ListMealPlanAssignmentsResponse
import com.budgetntr.proto.recipe.v1.ListMyEntitlementsRequest
import com.budgetntr.proto.recipe.v1.ListMyEntitlementsResponse
import com.budgetntr.proto.recipe.v1.ListProgressPhotosRequest
import com.budgetntr.proto.recipe.v1.ListProgressPhotosResponse
import com.budgetntr.proto.recipe.v1.ListProgressRequest
import com.budgetntr.proto.recipe.v1.ListProgressResponse
import com.budgetntr.proto.recipe.v1.PaymentSettingsProto
import com.budgetntr.proto.recipe.v1.ProgressEntry
import com.budgetntr.proto.recipe.v1.ProgressPhoto
import com.budgetntr.proto.recipe.v1.ProgressPose
import com.budgetntr.proto.recipe.v1.PublishCoachFeedbackRequest
import com.budgetntr.proto.recipe.v1.PublishCoachFeedbackResponse
import com.budgetntr.proto.recipe.v1.PublishExerciseRequest
import com.budgetntr.proto.recipe.v1.PublishRecipeRequest
import com.budgetntr.proto.recipe.v1.PublishRecipeResponse
import com.budgetntr.proto.recipe.v1.RecipeAiServiceGrpc
import com.budgetntr.proto.recipe.v1.RecipeAiServiceGrpcKt
import com.budgetntr.proto.recipe.v1.RecipeIngredientProto
import com.budgetntr.proto.recipe.v1.RecipeProto
import com.budgetntr.proto.recipe.v1.RequestCoachRequest
import com.budgetntr.proto.recipe.v1.RequestCoachResponse
import com.budgetntr.proto.recipe.v1.RequestTrustedAuthorRequest
import com.budgetntr.proto.recipe.v1.RespondCoachInviteRequest
import com.budgetntr.proto.recipe.v1.RespondCoachInviteResponse
import com.budgetntr.proto.recipe.v1.RespondMealPlanAssignmentRequest
import com.budgetntr.proto.recipe.v1.RespondMealPlanAssignmentResponse
import com.budgetntr.proto.recipe.v1.RevokeAccessRequest
import com.budgetntr.proto.recipe.v1.RevokeAccessResponse
import com.budgetntr.proto.recipe.v1.SaveExerciseRequest
import com.budgetntr.proto.recipe.v1.SaveProgressEntryRequest
import com.budgetntr.proto.recipe.v1.SaveProgressEntryResponse
import com.budgetntr.proto.recipe.v1.SearchExercisesRequest
import com.budgetntr.proto.recipe.v1.SearchExercisesResponse
import com.budgetntr.proto.recipe.v1.SearchMealPlansRequest
import com.budgetntr.proto.recipe.v1.SearchMealPlansResponse
import com.budgetntr.proto.recipe.v1.SearchRecipesRequest
import com.budgetntr.proto.recipe.v1.SearchRecipesResponse
import com.budgetntr.proto.recipe.v1.SetCoachSubscriptionAutoRenewRequest
import com.budgetntr.proto.recipe.v1.SetExerciseImageRequest
import com.budgetntr.proto.recipe.v1.SetExerciseMarkRequest
import com.budgetntr.proto.recipe.v1.SetExerciseMarkResponse
import com.budgetntr.proto.recipe.v1.SetMealPlanMarkRequest
import com.budgetntr.proto.recipe.v1.SetMealPlanMarkResponse
import com.budgetntr.proto.recipe.v1.SetProgressPhotoSharingRequest
import com.budgetntr.proto.recipe.v1.SetProgressPhotoSharingResponse
import com.budgetntr.proto.recipe.v1.SetRecipeImageRequest
import com.budgetntr.proto.recipe.v1.SetRecipeImageResponse
import com.budgetntr.proto.recipe.v1.SetRecipeMarkRequest
import com.budgetntr.proto.recipe.v1.SetRecipeMarkResponse
import com.budgetntr.proto.recipe.v1.SetUserBlockedRequest
import com.budgetntr.proto.recipe.v1.SubscribeCoachRequest
import com.budgetntr.proto.recipe.v1.UpdateCoachLinkProgressRequest
import com.budgetntr.proto.recipe.v1.UpdateCoachLinkRequest
import com.budgetntr.proto.recipe.v1.UpdateCoachLinkResponse
import com.budgetntr.proto.recipe.v1.UpdateMealPlanRequest
import com.budgetntr.proto.recipe.v1.UpdateMealPlanResponse
import com.budgetntr.proto.recipe.v1.UpdateRecipeRequest
import com.budgetntr.proto.recipe.v1.UpdateRecipeResponse
import com.google.protobuf.ByteString
import dev.andre.nutritionist.media.ImageSanitizer
import dev.andre.nutritionist.recipe.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.recipe.domain.model.MenuRequest
import dev.andre.nutritionist.recipe.domain.model.ProductId
import dev.andre.nutritionist.recipe.domain.model.RequestContext
import dev.andre.nutritionist.recipe.domain.model.UserId
import dev.andre.nutritionist.recipe.domain.service.AuthorStatus
import dev.andre.nutritionist.recipe.domain.service.AuthorStatusService
import dev.andre.nutritionist.recipe.domain.service.CardMark
import dev.andre.nutritionist.recipe.domain.service.CardMarkCounts
import dev.andre.nutritionist.recipe.domain.service.CardMarkService
import dev.andre.nutritionist.recipe.domain.service.CoachFeedbackService
import dev.andre.nutritionist.recipe.domain.service.CoachLinkService
import dev.andre.nutritionist.recipe.domain.service.CoachPaymentService
import dev.andre.nutritionist.recipe.domain.service.CoachingAccessService
import dev.andre.nutritionist.recipe.domain.service.CoachingEventService
import dev.andre.nutritionist.recipe.domain.service.CoachingStateException
import dev.andre.nutritionist.recipe.domain.service.DayMeasurements
import dev.andre.nutritionist.recipe.domain.service.DietaryTags
import dev.andre.nutritionist.recipe.domain.service.EntitlementService
import dev.andre.nutritionist.recipe.domain.service.ExerciseCardService
import dev.andre.nutritionist.recipe.domain.service.ExerciseSearch
import dev.andre.nutritionist.recipe.domain.service.ExerciseSource
import dev.andre.nutritionist.recipe.domain.service.MarkedCard
import dev.andre.nutritionist.recipe.domain.service.MealPlanService
import dev.andre.nutritionist.recipe.domain.service.PhotoPose
import dev.andre.nutritionist.recipe.domain.service.PlanAssignmentService
import dev.andre.nutritionist.recipe.domain.service.ProgressPhotoService
import dev.andre.nutritionist.recipe.domain.service.ProgressService
import dev.andre.nutritionist.recipe.domain.service.PublicationLimitException
import dev.andre.nutritionist.recipe.domain.service.RecipeCatalogService
import dev.andre.nutritionist.recipe.domain.service.RecipeMenuService
import dev.andre.nutritionist.recipe.domain.service.StoredProgressPhoto
import dev.andre.nutritionist.recipe.domain.service.UserBlockService
import dev.andre.nutritionist.recipe.domain.service.requireUserId
import dev.andre.nutritionist.recipe.infrastructure.grpc.client.AuthorPrivacy
import dev.andre.nutritionist.recipe.infrastructure.grpc.client.CatalogClient
import dev.andre.nutritionist.recipe.infrastructure.grpc.mapper.toCard
import dev.andre.nutritionist.recipe.infrastructure.grpc.mapper.toDomain
import dev.andre.nutritionist.recipe.infrastructure.grpc.mapper.toInstant
import dev.andre.nutritionist.recipe.infrastructure.grpc.mapper.toKindName
import dev.andre.nutritionist.recipe.infrastructure.grpc.mapper.toProto
import dev.andre.nutritionist.recipe.infrastructure.grpc.mapper.toVisibilityName
import dev.andre.nutritionist.recipe.infrastructure.llm.MenuUnavailable
import dev.andre.nutritionist.recipe.infrastructure.llm.QuotaExceeded
import dev.andre.nutritionist.recipe.infrastructure.redis.RedisMenuStore
import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import dev.andre.nutritionist.recipe.infrastructure.security.currentAuthContext
import dev.andre.nutritionist.recipe.persistence.entity.RecipeEntity
import dev.andre.nutritionist.recipe.persistence.repository.RecipeSearchCriteria
import dev.andre.nutritionist.recipe.persistence.repository.RecipeSourceFilter
import io.grpc.Context
import io.grpc.Contexts
import io.grpc.Grpc
import io.grpc.Metadata
import io.grpc.ServerCall
import io.grpc.ServerCallHandler
import io.grpc.ServerInterceptor
import io.grpc.Status
import io.grpc.StatusException
import io.grpc.kotlin.GrpcContextElement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.slf4j.MDCContext
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.grpc.server.GlobalServerInterceptor
import org.springframework.grpc.server.service.GrpcService
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.security.Principal
import java.time.LocalDate
import java.util.Base64
import java.util.UUID
import javax.net.ssl.SSLPeerUnverifiedException
import javax.security.auth.x500.X500Principal
import com.budgetntr.proto.recipe.v1.RecipeSourceFilter as ProtoRecipeSourceFilter

@GrpcService
class RecipeGrpcService(
    private val recipe: RecipeMenuService,
    private val catalogService: RecipeCatalogService? = null,
    private val mealPlanService: MealPlanService? = null,
    private val coachingAccessService: CoachingAccessService? = null,
    private val coachLinkService: CoachLinkService? = null,
    private val planAssignmentService: PlanAssignmentService? = null,
    private val entitlementService: EntitlementService? = null,
    private val redisStore: RedisMenuStore? = null,
    private val dispatchers: CoroutineDispatchers =
        dev.andre.nutritionist.recipe.coroutines
            .DefaultCoroutineDispatchers(),
    private val authorPrivacy: AuthorPrivacy? = null,
    private val coachFeedback: CoachFeedbackService? = null,
    private val coachingEvents: CoachingEventService? = null,
    private val authorStatus: AuthorStatusService? = null,
    private val cardMarks: CardMarkService? = null,
    private val progress: ProgressService? = null,
    private val progressPhotos: ProgressPhotoService? = null,
    private val catalogClient: CatalogClient? = null,
    private val userBlocks: UserBlockService? = null,
    private val exerciseCards: ExerciseCardService? = null,
    private val coachPayments: CoachPaymentService? = null,
) : RecipeAiServiceGrpcKt.RecipeAiServiceCoroutineImplBase() {
    private val logger = LoggerFactory.getLogger(javaClass)

    private fun requireCatalog(): RecipeCatalogService = checkNotNull(catalogService) { "RecipeCatalogService is not configured" }

    private fun requireMealPlan(): MealPlanService = checkNotNull(mealPlanService) { "MealPlanService is not configured" }

    private fun requireCoaching(): CoachingAccessService = checkNotNull(coachingAccessService) { "CoachingAccessService is not configured" }

    private fun requireLinks(): CoachLinkService = checkNotNull(coachLinkService) { "CoachLinkService is not configured" }

    private fun requireAssignments(): PlanAssignmentService =
        checkNotNull(planAssignmentService) { "PlanAssignmentService is not configured" }

    private fun requireEntitlements(): EntitlementService = checkNotNull(entitlementService) { "EntitlementService is not configured" }

    // =========================================================================
    // Существующие RPC генерации меню
    // =========================================================================

    override fun generateWeekMenu(request: GenerateWeekMenuRequest): Flow<GenerateWeekMenuResponse> {
        val auth = currentAuthContext()
        val userId =
            auth.userId ?: RecipeIdentityInterceptor.requestContext
                .get()
                ?.user
                ?.raw
                ?: throw Status.UNAUTHENTICATED.asException()
        val context = RecipeIdentityInterceptor.requestContext.get() ?: RequestContext(UserId(userId))
        val logging = mapOf("userId" to userId)

        return flow {
            val input =
                MenuRequest(
                    request.dailyCalories,
                    request.weeklyBudgetMinor,
                    productIds(request.excludedProductIdsList).sortedBy { it.raw },
                    productIds(request.preferredProductIdsList),
                )
            val menu = recipe.generate(input, context)
            menu.daysList.forEach { emit(GenerateWeekMenuResponse.newBuilder().setDayReady(it).build()) }
            emit(GenerateWeekMenuResponse.newBuilder().setFinal(menu.summary).build())
        }.catch { failure ->
            val status = mapFailure(failure)
            throw status.asException()
        }.flowOn(dispatchers.io + MDCContext(logging))
    }

    override suspend fun generateMealPlan(request: GenerateMealPlanRequest): GenerateMealPlanResponse {
        val auth = currentAuthContext()
        val userId =
            auth.userId ?: RecipeIdentityInterceptor.requestContext
                .get()
                ?.user
                ?.raw
                ?: "usr_test_flow"
        val context = RecipeIdentityInterceptor.requestContext.get() ?: RequestContext(UserId(userId))
        val logging = mapOf("userId" to userId)

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val domainReq = request.toDomain()
                val plan = recipe.generateMealPlan(domainReq, context)
                plan.toProto()
            } catch (failure: Exception) {
                val status = mapFailure(failure)
                throw status.asException()
            }
        }
    }

    // =========================================================================
    // Управление рецептами
    // =========================================================================

    override suspend fun searchRecipes(request: SearchRecipesRequest): SearchRecipesResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val result =
                    requireCatalog().searchRecipes(
                        query = request.query.takeIf { it.isNotBlank() },
                        authorType = request.authorType.name,
                        visibility = request.visibility.name,
                        pageSize = request.pageSize,
                        pageToken = request.pageToken.takeIf { it.isNotBlank() },
                        authContext = auth,
                        sourceAndBounds =
                            RecipeSearchCriteria(
                                source =
                                    when (request.source) {
                                        ProtoRecipeSourceFilter.RECIPE_SOURCE_FILTER_SYSTEM -> RecipeSourceFilter.SYSTEM

                                        ProtoRecipeSourceFilter.RECIPE_SOURCE_FILTER_MINE -> RecipeSourceFilter.MINE

                                        ProtoRecipeSourceFilter.RECIPE_SOURCE_FILTER_COMMUNITY -> RecipeSourceFilter.COMMUNITY

                                        ProtoRecipeSourceFilter.RECIPE_SOURCE_FILTER_UNSPECIFIED,
                                        ProtoRecipeSourceFilter.UNRECOGNIZED,
                                        -> RecipeSourceFilter.ALL
                                    },
                                authorId = request.authorId.takeIf { it.isNotBlank() },
                                tags = DietaryTags.parse(request.tagsList),
                                minCalories = if (request.hasMinCalories()) BigDecimal.valueOf(request.minCalories) else null,
                                maxCalories = if (request.hasMaxCalories()) BigDecimal.valueOf(request.maxCalories) else null,
                                minProteins = if (request.hasMinProteins()) BigDecimal.valueOf(request.minProteins) else null,
                                maxProteins = if (request.hasMaxProteins()) BigDecimal.valueOf(request.maxProteins) else null,
                                minFats = if (request.hasMinFats()) BigDecimal.valueOf(request.minFats) else null,
                                maxFats = if (request.hasMaxFats()) BigDecimal.valueOf(request.maxFats) else null,
                                minCarbs = if (request.hasMinCarbs()) BigDecimal.valueOf(request.minCarbs) else null,
                                maxCarbs = if (request.hasMaxCarbs()) BigDecimal.valueOf(request.maxCarbs) else null,
                                excludedAuthorIds =
                                    auth.userId
                                        ?.let { userBlocks?.blockedBy(it) }
                                        .orEmpty()
                                        .toSet(),
                            ),
                    )
                SearchRecipesResponse
                    .newBuilder()
                    .addAllRecipes(result.items.map { it.toProto() })
                    .setNextPageToken(result.nextPageToken)
                    .setTotalCount(result.totalCount)
                    .build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun getRecipe(request: GetRecipeRequest): GetRecipeResponse {
        val auth = currentAuthContext()
        val caller = callerContext(auth.userId)
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        val recipeId =
            runCatching { UUID.fromString(request.recipeId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid recipe_id format").asException() }

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val cacheKey = "recipe:public:$recipeId"
                // Проверяем Redis-кэш для публичных рецептов
                val cachedBytes = redisStore?.readCachedRecipe(cacheKey)
                if (cachedBytes != null) {
                    val proto = runCatching { RecipeProto.parseFrom(cachedBytes) }.getOrNull()
                    if (proto != null && proto.visibility.name.contains("PUBLIC")) {
                        return@withContext GetRecipeResponse.newBuilder().setRecipe(proto).build()
                    }
                }

                val recipeEntity = repaired(requireCatalog().getRecipe(recipeId, auth), auth, caller)
                val recipeProto = recipeEntity.toProto(includeIngredients = true)

                // Если рецепт публичный, сохраняем в Redis-кэш
                if (recipeEntity.visibility.equals("PUBLIC", ignoreCase = true)) {
                    runCatching {
                        redisStore?.writeCachedRecipe(cacheKey, recipeProto.toByteArray())
                    }
                }

                GetRecipeResponse.newBuilder().setRecipe(recipeProto).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    /** Ингредиенту с карточкой каталога, но без КБЖУ (так приходил состав от ИИ), даются значения карточки. */
    private suspend fun withCatalogNutrition(
        ingredients: List<RecipeIngredientProto>,
        context: RequestContext?,
    ): List<RecipeIngredientProto> {
        val missing = ingredients.filter { it.lacksNutrition() }.mapNotNull { productId(it.productId) }
        if (missing.isEmpty() || context == null) return ingredients
        val known = catalogClient?.nutritionOf(missing, context) ?: return ingredients
        return ingredients.map { item ->
            val facts = productId(item.productId)?.let(known::get)
            if (facts == null || !item.lacksNutrition()) {
                item
            } else {
                item
                    .toBuilder()
                    .setCaloriesPer100G(facts.calories)
                    .setProteinsPer100G(facts.proteinsGrams)
                    .setFatsPer100G(facts.fatsGrams)
                    .setCarbsPer100G(facts.carbsGrams)
                    .build()
            }
        }
    }

    /** Рецепты, сохранённые без КБЖУ, пересчитываются, когда их открывают. */
    private suspend fun repaired(
        recipe: RecipeEntity,
        auth: AuthContext,
        context: RequestContext?,
    ): RecipeEntity {
        val empty = recipe.caloriesPer100g.signum() <= 0
        val ids = recipe.ingredients.mapNotNull { it.productId?.toString()?.let(::productId) }
        if (!empty || ids.isEmpty() || context == null) return recipe
        val known = catalogClient?.nutritionOf(ids, context).orEmpty().filterValues { it.calories > 0 }
        if (known.isEmpty()) return recipe
        return requireCatalog().fillIngredientNutrition(recipe.id, known.mapKeys { UUID.fromString(it.key.raw) }, auth)
    }

    private fun productId(raw: String): ProductId? = raw.takeIf { it.isNotBlank() }?.let(::ProductId)

    private fun RecipeIngredientProto.lacksNutrition(): Boolean =
        productId.isNotBlank() &&
            caloriesPer100G == 0.0 &&
            proteinsPer100G == 0.0 &&
            fatsPer100G == 0.0 &&
            carbsPer100G == 0.0

    private fun callerContext(userId: String?): RequestContext? =
        RecipeIdentityInterceptor.requestContext.get() ?: userId?.let { RequestContext(UserId(it)) }

    override suspend fun createRecipe(request: CreateRecipeRequest): CreateRecipeResponse {
        val auth = currentAuthContext()
        val caller = callerContext(auth.userId)
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        val requestedId = parseOptionalId(request.recipeId, "recipe_id")
        val requestedOrigin = parseOptionalId(request.originRecipeId, "origin_recipe_id")

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                // Согласие автора на копирование проверяется до транзакции, как и при обычном копировании.
                val originId = requestedOrigin?.takeIf { requireCatalog().isReadable(it, auth) }
                if (originId != null) requireCopyConsent(originId, auth)
                // Каталог спрашивается до транзакции.
                val ingredients = withCatalogNutrition(request.ingredientsList, caller)
                val created =
                    requireCatalog().createRecipe(
                        title = request.title,
                        description = request.description.takeIf { it.isNotBlank() },
                        instructions = request.instructions.takeIf { it.isNotBlank() },
                        visibility = request.visibility.name,
                        servingsCount = request.servingsCount,
                        ingredients = ingredients,
                        authContext = auth,
                        tags = DietaryTags.parse(request.tagsList),
                        recipeId = requestedId,
                        originId = originId,
                    )
                if (requestedId != null) redisStore?.evictCachedRecipe("recipe:public:$requestedId")
                CreateRecipeResponse.newBuilder().setRecipe(created.toProto()).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun updateRecipe(request: UpdateRecipeRequest): UpdateRecipeResponse {
        val auth = currentAuthContext()
        val caller = callerContext(auth.userId)
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        val recipeId =
            runCatching { UUID.fromString(request.recipeId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid recipe_id format").asException() }

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val ingredients = withCatalogNutrition(request.ingredientsList, caller)
                val updated =
                    requireCatalog().updateRecipe(
                        recipeId = recipeId,
                        title = request.title,
                        description = request.description.takeIf { it.isNotBlank() },
                        instructions = request.instructions.takeIf { it.isNotBlank() },
                        visibility = request.visibility.name,
                        servingsCount = request.servingsCount,
                        ingredients = ingredients,
                        authContext = auth,
                        overrideNutrition = request.overrideNutrition,
                        caloriesPer100g = request.caloriesPer100G,
                        proteinsPer100g = request.proteinsPer100G,
                        fatsPer100g = request.fatsPer100G,
                        carbsPer100g = request.carbsPer100G,
                        tags =
                            if (request.hasTagSelection()) {
                                DietaryTags.parse(request.tagSelection.tagsList)
                            } else {
                                null
                            },
                    )
                // Инвалидация Redis-кэша
                redisStore?.evictCachedRecipe("recipe:public:$recipeId")

                UpdateRecipeResponse.newBuilder().setRecipe(updated.toProto()).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun deleteRecipe(request: DeleteRecipeRequest): DeleteRecipeResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        val recipeId =
            runCatching { UUID.fromString(request.recipeId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid recipe_id format").asException() }

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val success = requireCatalog().deleteRecipe(recipeId, auth)
                redisStore?.evictCachedRecipe("recipe:public:$recipeId")
                DeleteRecipeResponse.newBuilder().setSuccess(success).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun forkRecipe(request: ForkRecipeRequest): ForkRecipeResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        val originId =
            runCatching { UUID.fromString(request.sourceRecipeId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid source_recipe_id format").asException() }

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                // Сетевая проверка выполняется до транзакции копирования.
                requireCopyConsent(originId, auth)
                val forked =
                    requireCatalog().forkRecipe(
                        originRecipeId = originId,
                        newTitle = request.newTitle.takeIf { it.isNotBlank() },
                        authContext = auth,
                    )
                ForkRecipeResponse.newBuilder().setRecipe(forked.toProto()).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun setRecipeMark(request: SetRecipeMarkRequest): SetRecipeMarkResponse {
        val counts = setCardMark(MarkedCard.RECIPE, request.recipeId, request.kind, request.active)
        redisStore?.evictCachedRecipe("recipe:public:${request.recipeId}")
        return SetRecipeMarkResponse
            .newBuilder()
            .setLikesCount(counts.likes)
            .setCopiesCount(counts.copies)
            .build()
    }

    override suspend fun setMealPlanMark(request: SetMealPlanMarkRequest): SetMealPlanMarkResponse {
        val counts = setCardMark(MarkedCard.MEAL_PLAN, request.mealPlanId, request.kind, request.active)
        return SetMealPlanMarkResponse
            .newBuilder()
            .setLikesCount(counts.likes)
            .setCopiesCount(counts.copies)
            .build()
    }

    private suspend fun setCardMark(
        card: MarkedCard,
        rawId: String,
        kind: CardMarkKind,
        active: Boolean,
    ): CardMarkCounts {
        val auth = currentAuthContext()
        val userId =
            auth.userId?.takeIf { it.isNotBlank() }
                ?: throw Status.UNAUTHENTICATED.withDescription("Authentication required").asException()
        val id =
            runCatching { UUID.fromString(rawId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid card id format").asException() }
        val mark =
            when (kind) {
                CardMarkKind.CARD_MARK_KIND_LIKE -> CardMark.LIKE

                CardMarkKind.CARD_MARK_KIND_COPY -> CardMark.COPY

                CardMarkKind.CARD_MARK_KIND_UNSPECIFIED,
                CardMarkKind.UNRECOGNIZED,
                -> throw Status.INVALID_ARGUMENT.withDescription("Mark kind is required").asException()
            }
        val service = cardMarks ?: throw Status.UNIMPLEMENTED.withDescription("Marks are not available").asException()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to userId))) {
            try {
                service.setMark(card, id, userId, mark, active)
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun publishRecipe(request: PublishRecipeRequest): PublishRecipeResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        val recipeId =
            runCatching { UUID.fromString(request.recipeId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid recipe_id format").asException() }

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val published =
                    requireCatalog().publishRecipe(
                        recipeId = recipeId,
                        visibility = request.visibility.name,
                        authContext = auth,
                    )
                redisStore?.evictCachedRecipe("recipe:public:$recipeId")
                PublishRecipeResponse.newBuilder().setRecipe(published.toProto()).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun setRecipeImage(request: SetRecipeImageRequest): SetRecipeImageResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        val recipeId =
            runCatching { UUID.fromString(request.recipeId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid recipe_id format").asException() }

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val content = request.content.toByteArray()
                val image = content.takeIf { it.isNotEmpty() }?.let(ImageSanitizer::sanitize)
                val updated = requireCatalog().setRecipeImage(recipeId, image, auth)
                redisStore?.evictCachedRecipe("recipe:public:$recipeId")
                SetRecipeImageResponse.newBuilder().setRecipe(updated.toProto()).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun getRecipeImage(request: GetRecipeImageRequest): GetRecipeImageResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        val imageId =
            runCatching { UUID.fromString(request.imageId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid image_id format").asException() }

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                GetRecipeImageResponse
                    .newBuilder()
                    .setContent(ByteString.copyFrom(requireCatalog().getRecipeImage(imageId, auth)))
                    .setContentType(ImageSanitizer.CONTENT_TYPE)
                    .build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    // =========================================================================
    // Карточки упражнений: как рецепты — свои, системные, сообщества, публикация, отметки и фото
    // =========================================================================

    private fun requireExercises(): ExerciseCardService =
        exerciseCards ?: throw Status.UNIMPLEMENTED.withDescription("Exercise cards are not available").asException()

    private suspend fun <T> exerciseCall(block: (AuthContext) -> T): T {
        val auth = currentAuthContext()
        requireExercises()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to (auth.userId ?: "anonymous")))) {
            try {
                block(auth)
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    private fun exerciseId(raw: String): UUID =
        runCatching { UUID.fromString(raw) }
            .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid exercise_id format").asException() }

    override suspend fun searchExercises(request: SearchExercisesRequest): SearchExercisesResponse =
        exerciseCall { auth ->
            val source =
                when (request.source) {
                    ProtoRecipeSourceFilter.RECIPE_SOURCE_FILTER_SYSTEM -> ExerciseSource.SYSTEM

                    ProtoRecipeSourceFilter.RECIPE_SOURCE_FILTER_MINE -> ExerciseSource.MINE

                    ProtoRecipeSourceFilter.RECIPE_SOURCE_FILTER_COMMUNITY -> ExerciseSource.COMMUNITY

                    ProtoRecipeSourceFilter.RECIPE_SOURCE_FILTER_UNSPECIFIED,
                    ProtoRecipeSourceFilter.UNRECOGNIZED,
                    -> ExerciseSource.ALL
                }
            val page =
                requireExercises().search(
                    ExerciseSearch(
                        query = request.query,
                        source = source,
                        kind = request.kind.takeIf { it != ExerciseKind.EXERCISE_KIND_UNSPECIFIED }?.toKindName(),
                        pageSize = request.pageSize.takeIf { it > 0 } ?: DEFAULT_EXERCISE_PAGE,
                        offset = request.pageToken.toIntOrNull() ?: 0,
                    ),
                    auth,
                )
            SearchExercisesResponse
                .newBuilder()
                .addAllExercises(page.items.map { it.toProto() })
                .setNextPageToken(page.nextOffset?.toString().orEmpty())
                .build()
        }

    override suspend fun getExercise(request: GetExerciseRequest): ExerciseResponse =
        exerciseCall { auth ->
            ExerciseResponse.newBuilder().setExercise(requireExercises().get(exerciseId(request.exerciseId), auth).toProto()).build()
        }

    override suspend fun saveExercise(request: SaveExerciseRequest): ExerciseResponse =
        exerciseCall { auth ->
            exerciseId(request.exercise.id)
            val saved = requireExercises().save(request.exercise.toCard(), auth)
            // Копия чужой опубликованной карточки засчитывается автору оригинала.
            val origin = saved.originExerciseId
            val caller = auth.userId
            if (origin != null && caller != null && saved.version == 1L) cardMarks?.countCopy(MarkedCard.EXERCISE, origin, caller)
            ExerciseResponse.newBuilder().setExercise(saved.toProto()).build()
        }

    override suspend fun deleteExercise(request: DeleteExerciseRequest): DeleteExerciseResponse =
        exerciseCall { auth ->
            DeleteExerciseResponse.newBuilder().setSuccess(requireExercises().delete(exerciseId(request.exerciseId), auth)).build()
        }

    override suspend fun publishExercise(request: PublishExerciseRequest): ExerciseResponse =
        exerciseCall { auth ->
            val visibility =
                request.visibility.toVisibilityName()
                    ?: throw IllegalArgumentException("visibility is required")
            ExerciseResponse
                .newBuilder()
                .setExercise(requireExercises().publish(exerciseId(request.exerciseId), visibility, auth).toProto())
                .build()
        }

    override suspend fun setExerciseMark(request: SetExerciseMarkRequest): SetExerciseMarkResponse {
        val counts = setCardMark(MarkedCard.EXERCISE, request.exerciseId, request.kind, request.active)
        return SetExerciseMarkResponse
            .newBuilder()
            .setLikesCount(counts.likes)
            .setCopiesCount(counts.copies)
            .build()
    }

    override suspend fun setExerciseImage(request: SetExerciseImageRequest): ExerciseResponse =
        exerciseCall { auth ->
            val content = request.content.toByteArray()
            val image = content.takeIf { it.isNotEmpty() }?.let(ImageSanitizer::sanitize)
            ExerciseResponse
                .newBuilder()
                .setExercise(requireExercises().setImage(exerciseId(request.exerciseId), image, auth).toProto())
                .build()
        }

    override suspend fun getExerciseImage(request: GetExerciseImageRequest): GetRecipeImageResponse =
        exerciseCall { auth ->
            GetRecipeImageResponse
                .newBuilder()
                .setContent(ByteString.copyFrom(requireExercises().getImage(exerciseId(request.imageId), auth)))
                .setContentType(ImageSanitizer.CONTENT_TYPE)
                .build()
        }

    // =========================================================================
    // Управление планами питания (меню)
    // =========================================================================

    override suspend fun searchMealPlans(request: SearchMealPlansRequest): SearchMealPlansResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val result =
                    requireMealPlan().searchMealPlans(
                        query = request.query.takeIf { it.isNotBlank() },
                        authorType = request.authorType.name,
                        visibility = request.visibility.name,
                        pageSize = request.pageSize,
                        pageToken = request.pageToken.takeIf { it.isNotBlank() },
                        authContext = auth,
                        authorId = request.authorId.takeIf { it.isNotBlank() },
                    )
                SearchMealPlansResponse
                    .newBuilder()
                    .addAllMealPlans(result.items.map { it.toProto(includeItems = false) })
                    .setNextPageToken(result.nextPageToken)
                    .setTotalCount(result.totalCount)
                    .build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun getMealPlan(request: GetMealPlanRequest): GetMealPlanResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        val planId =
            runCatching { UUID.fromString(request.planId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid plan_id format").asException() }

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val (planEntity, canViewItems) = requireMealPlan().getMealPlan(planId, auth)
                GetMealPlanResponse
                    .newBuilder()
                    .setMealPlan(planEntity.toProto(includeItems = canViewItems))
                    .build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun createMealPlan(request: CreateMealPlanRequest): CreateMealPlanResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val created =
                    requireMealPlan().createMealPlan(
                        title = request.title,
                        description = request.description.takeIf { it.isNotBlank() },
                        durationDays = request.durationDays,
                        visibility = request.visibility.name,
                        accessMode = request.accessMode.name,
                        priceAmountMinor = request.priceAmountMinor,
                        currency = request.currency,
                        items = request.itemsList,
                        authContext = auth,
                        clientId = request.clientId,
                        planId = runCatching { UUID.fromString(request.planId) }.getOrNull(),
                        kind = request.kind.name,
                    )
                CreateMealPlanResponse.newBuilder().setMealPlan(created.toProto()).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun updateMealPlan(request: UpdateMealPlanRequest): UpdateMealPlanResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        val planId =
            runCatching { UUID.fromString(request.planId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid plan_id format").asException() }

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val updated =
                    requireMealPlan().updateMealPlan(
                        planId = planId,
                        title = request.title,
                        description = request.description.takeIf { it.isNotBlank() },
                        durationDays = request.durationDays,
                        visibility = request.visibility.name,
                        accessMode = request.accessMode.name,
                        priceAmountMinor = request.priceAmountMinor,
                        currency = request.currency,
                        items = request.itemsList,
                        authContext = auth,
                    )
                UpdateMealPlanResponse.newBuilder().setMealPlan(updated.toProto()).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun deleteMealPlan(request: DeleteMealPlanRequest): DeleteMealPlanResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        val planId =
            runCatching { UUID.fromString(request.planId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid plan_id format").asException() }

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val success = requireMealPlan().deleteMealPlan(planId, auth)
                DeleteMealPlanResponse.newBuilder().setSuccess(success).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    // =========================================================================
    // Тренерский доступ и Entitlements
    // =========================================================================

    override suspend fun inviteStudent(request: InviteStudentRequest): InviteStudentResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val link =
                    requireLinks().invite(
                        studentId = request.studentId,
                        canViewDiary = request.canViewDiary,
                        auth = auth,
                    )
                InviteStudentResponse.newBuilder().setLink(link.toProto()).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun respondCoachInvite(request: RespondCoachInviteRequest): RespondCoachInviteResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        val linkId =
            runCatching { UUID.fromString(request.linkId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid link_id format").asException() }

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val link =
                    requireLinks().respond(
                        linkId = linkId,
                        accept = request.accept,
                        canViewDiary = if (request.hasCanViewDiary()) request.canViewDiary else null,
                        auth = auth,
                    )
                RespondCoachInviteResponse.newBuilder().setLink(link.toProto()).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun listCoachLinks(request: ListCoachLinksRequest): ListCoachLinksResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val links =
                    requireCoaching().listCoachLinks(
                        statusFilter = request.statusFilter.name,
                        authContext = auth,
                    )
                val activeIds = links.filter { it.status == "ACTIVE" }.map { it.id }
                val feedbackByLink = coachFeedback?.latestByLink(activeIds).orEmpty()
                ListCoachLinksResponse
                    .newBuilder()
                    .addAllLinks(links.map { it.toProto(feedbackByLink[it.id].orEmpty()) })
                    .build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun publishCoachFeedback(request: PublishCoachFeedbackRequest): PublishCoachFeedbackResponse {
        val userId = currentAuthContext().userId ?: throw Status.UNAUTHENTICATED.asException()
        val key =
            RecipeIdentityInterceptor.feedbackKey.get()
                ?: throw Status.INVALID_ARGUMENT.withDescription("idempotency-key is required").asException()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to userId))) {
            try {
                val service = checkNotNull(coachFeedback) { "Coach feedback service is not configured" }
                val feedback =
                    service.publish(
                        UUID.fromString(request.linkId),
                        userId,
                        key,
                        request.feedback,
                        day = request.day.takeIf { it.isNotBlank() }?.let(::parseDay),
                        approved = request.approved,
                    )
                PublishCoachFeedbackResponse.newBuilder().setFeedback(feedback).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun listCoachDayNotes(request: ListCoachDayNotesRequest): ListCoachDayNotesResponse {
        val userId = currentAuthContext().userId ?: throw Status.UNAUTHENTICATED.asException()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to userId))) {
            try {
                val service = checkNotNull(coachFeedback) { "Coach feedback service is not configured" }
                val notes =
                    service.dayNotes(
                        UUID.fromString(request.linkId),
                        userId,
                        parseDay(request.from),
                        parseDay(request.to),
                    )
                ListCoachDayNotesResponse
                    .newBuilder()
                    .addAllNotes(
                        notes.map {
                            CoachDayNote
                                .newBuilder()
                                .setDay(it.day.toString())
                                .setComment(it.comment)
                                .setApproved(it.approved)
                                .build()
                        },
                    ).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun saveProgressEntry(request: SaveProgressEntryRequest): SaveProgressEntryResponse {
        val userId = currentAuthContext().userId ?: throw Status.UNAUTHENTICATED.asException()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to userId))) {
            try {
                val entry = request.entry
                val saved =
                    requireProgress().save(
                        userId,
                        DayMeasurements(
                            day = parseDay(entry.day),
                            weightKg = if (entry.hasWeightKg()) BigDecimal.valueOf(entry.weightKg) else null,
                            waistCm = if (entry.hasWaistCm()) BigDecimal.valueOf(entry.waistCm) else null,
                            hipsCm = if (entry.hasHipsCm()) BigDecimal.valueOf(entry.hipsCm) else null,
                            chestCm = if (entry.hasChestCm()) BigDecimal.valueOf(entry.chestCm) else null,
                            comment = entry.comment,
                        ),
                    )
                SaveProgressEntryResponse.newBuilder().setEntry(saved.toProgressProto()).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun listProgress(request: ListProgressRequest): ListProgressResponse {
        val userId = currentAuthContext().userId ?: throw Status.UNAUTHENTICATED.asException()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to userId))) {
            try {
                val entries =
                    requireProgress().list(
                        requesterId = userId,
                        ownerId = request.userId.ifBlank { userId },
                        from = parseDay(request.from),
                        to = parseDay(request.to),
                    )
                ListProgressResponse.newBuilder().addAllEntries(entries.map { it.toProgressProto() }).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun addProgressPhoto(request: AddProgressPhotoRequest): AddProgressPhotoResponse =
        photoCall { userId ->
            val photo = StoredProgressPhoto(parsePhotoId(request.id), parseDay(request.day), request.pose.toDomain())
            requirePhotos().add(userId, photo, request.content.toByteArray())
            AddProgressPhotoResponse.newBuilder().setPhoto(photo.toProto()).build()
        }

    override suspend fun listProgressPhotos(request: ListProgressPhotosRequest): ListProgressPhotosResponse =
        photoCall { userId ->
            val album = requirePhotos().album(userId, request.userId.ifBlank { userId })
            ListProgressPhotosResponse
                .newBuilder()
                .addAllPhotos(album.photos.map { it.toProto() })
                .setSharedWithCoach(album.sharedWithCoach)
                .build()
        }

    override suspend fun getProgressPhoto(request: GetProgressPhotoRequest): GetProgressPhotoResponse =
        photoCall { userId ->
            GetProgressPhotoResponse
                .newBuilder()
                .setContent(ByteString.copyFrom(requirePhotos().content(userId, parsePhotoId(request.id))))
                .setContentType(ImageSanitizer.CONTENT_TYPE)
                .build()
        }

    override suspend fun deleteProgressPhoto(request: DeleteProgressPhotoRequest): DeleteProgressPhotoResponse =
        photoCall { userId ->
            requirePhotos().delete(userId, parsePhotoId(request.id))
            DeleteProgressPhotoResponse.getDefaultInstance()
        }

    override suspend fun setProgressPhotoSharing(request: SetProgressPhotoSharingRequest): SetProgressPhotoSharingResponse =
        photoCall { userId ->
            requirePhotos().share(userId, request.sharedWithCoach)
            SetProgressPhotoSharingResponse.newBuilder().setSharedWithCoach(request.sharedWithCoach).build()
        }

    private suspend fun <T> photoCall(block: (String) -> T): T {
        val userId = currentAuthContext().userId ?: throw Status.UNAUTHENTICATED.asException()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to userId))) {
            try {
                block(userId)
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    private fun requirePhotos(): ProgressPhotoService = checkNotNull(progressPhotos) { "Photo service is not configured" }

    private fun parsePhotoId(raw: String): UUID =
        runCatching { UUID.fromString(raw) }.getOrElse { throw IllegalArgumentException("Invalid photo id") }

    private fun ProgressPose.toDomain(): PhotoPose =
        when (this) {
            ProgressPose.PROGRESS_POSE_FRONT -> {
                PhotoPose.FRONT
            }

            ProgressPose.PROGRESS_POSE_SIDE -> {
                PhotoPose.SIDE
            }

            ProgressPose.PROGRESS_POSE_BACK -> {
                PhotoPose.BACK
            }

            ProgressPose.PROGRESS_POSE_UNSPECIFIED, ProgressPose.UNRECOGNIZED -> {
                throw IllegalArgumentException("The pose is required")
            }
        }

    private fun StoredProgressPhoto.toProto(): ProgressPhoto =
        ProgressPhoto
            .newBuilder()
            .setId(id.toString())
            .setDay(day.toString())
            .setPose(
                when (pose) {
                    PhotoPose.FRONT -> ProgressPose.PROGRESS_POSE_FRONT
                    PhotoPose.SIDE -> ProgressPose.PROGRESS_POSE_SIDE
                    PhotoPose.BACK -> ProgressPose.PROGRESS_POSE_BACK
                },
            ).build()

    private fun requireProgress(): ProgressService = checkNotNull(progress) { "ProgressService is not configured" }

    private fun DayMeasurements.toProgressProto(): ProgressEntry {
        val builder = ProgressEntry.newBuilder().setDay(day.toString()).setComment(comment)
        weightKg?.let { builder.setWeightKg(it.toDouble()) }
        waistCm?.let { builder.setWaistCm(it.toDouble()) }
        hipsCm?.let { builder.setHipsCm(it.toDouble()) }
        chestCm?.let { builder.setChestCm(it.toDouble()) }
        return builder.build()
    }

    private fun parseDay(raw: String): LocalDate =
        runCatching { LocalDate.parse(raw) }
            .getOrElse { throw IllegalArgumentException("Invalid date: $raw") }

    override suspend fun grantAccess(request: GrantAccessRequest): GrantAccessResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        val targetId =
            runCatching { UUID.fromString(request.targetId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid target_id format").asException() }

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val expiresAt = if (request.hasExpiresAt()) request.expiresAt.toInstant() else null
                val grant =
                    requireEntitlements().grant(
                        targetUserId = request.userId,
                        targetType = request.targetType,
                        targetId = targetId,
                        grantSource = request.grantSource.name,
                        expiresAt = expiresAt,
                        auth = auth,
                    )
                GrantAccessResponse.newBuilder().setGrant(grant.toProto()).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun revokeAccess(request: RevokeAccessRequest): RevokeAccessResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        val grantId =
            runCatching { UUID.fromString(request.grantId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid grant_id format").asException() }

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val success = requireEntitlements().revoke(grantId, auth)
                RevokeAccessResponse.newBuilder().setSuccess(success).build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun checkCoachAccess(request: CheckCoachAccessRequest): CheckCoachAccessResponse {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                val (hasAccess, canViewDiary) =
                    requireCoaching().checkCoachAccess(
                        coachId = request.coachId,
                        studentId = request.studentId,
                        authContext = auth,
                    )
                CheckCoachAccessResponse
                    .newBuilder()
                    .setHasAccess(hasAccess)
                    .setCanViewDiary(canViewDiary)
                    .build()
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    override suspend fun requestCoach(request: RequestCoachRequest): RequestCoachResponse =
        coachingCall { auth ->
            val link = requireLinks().request(request.coachId, request.canViewDiary, auth)
            RequestCoachResponse.newBuilder().setLink(link.toProto()).build()
        }

    override suspend fun updateCoachLink(request: UpdateCoachLinkRequest): UpdateCoachLinkResponse =
        coachingCall { auth ->
            val link = requireLinks().updateDiaryPermission(uuid(request.linkId, "link_id"), request.canViewDiary, auth)
            UpdateCoachLinkResponse.newBuilder().setLink(link.toProto()).build()
        }

    override suspend fun updateCoachLinkProgress(request: UpdateCoachLinkProgressRequest): UpdateCoachLinkResponse =
        coachingCall { auth ->
            val link =
                requireLinks().updateProgressPermission(uuid(request.linkId, "link_id"), request.canViewProgress, auth)
            UpdateCoachLinkResponse.newBuilder().setLink(link.toProto()).build()
        }

    override suspend fun setUserBlocked(request: SetUserBlockedRequest): BlockedUsersResponse =
        coachingCall { auth ->
            blockedUsers(checkNotNull(userBlocks) { "UserBlockService is not configured" }.set(request.userId, request.blocked, auth))
        }

    override suspend fun listBlockedUsers(request: ListBlockedUsersRequest): BlockedUsersResponse =
        coachingCall { auth ->
            val service = checkNotNull(userBlocks) { "UserBlockService is not configured" }
            blockedUsers(service.blockedBy(auth.requireUserId()))
        }

    private fun blockedUsers(ids: List<String>): BlockedUsersResponse = BlockedUsersResponse.newBuilder().addAllUserIds(ids).build()

    override suspend fun endCoachLink(request: EndCoachLinkRequest): EndCoachLinkResponse =
        coachingCall { auth ->
            val link = requireLinks().end(uuid(request.linkId, "link_id"), auth)
            EndCoachLinkResponse.newBuilder().setLink(link.toProto()).build()
        }

    override suspend fun assignMealPlan(request: AssignMealPlanRequest): AssignMealPlanResponse =
        coachingCall { auth ->
            val view =
                requireAssignments().assign(
                    linkId = uuid(request.linkId, "link_id"),
                    planId = uuid(request.planId, "plan_id"),
                    note = request.note,
                    suggestedStartDate = request.suggestedStartDate,
                    auth = auth,
                    dayOffsets = request.dayOffsetsList,
                    placeOnDate = request.placeOnDate,
                )
            AssignMealPlanResponse.newBuilder().setAssignment(view.toProto()).build()
        }

    override suspend fun respondMealPlanAssignment(request: RespondMealPlanAssignmentRequest): RespondMealPlanAssignmentResponse =
        coachingCall { auth ->
            val view =
                requireAssignments().respond(
                    assignmentId = uuid(request.assignmentId, "assignment_id"),
                    accept = request.accept,
                    startDate = request.startDate,
                    auth = auth,
                )
            RespondMealPlanAssignmentResponse.newBuilder().setAssignment(view.toProto()).build()
        }

    override suspend fun cancelMealPlanAssignment(request: CancelMealPlanAssignmentRequest): CancelMealPlanAssignmentResponse =
        coachingCall { auth ->
            val view = requireAssignments().cancel(uuid(request.assignmentId, "assignment_id"), auth)
            CancelMealPlanAssignmentResponse.newBuilder().setAssignment(view.toProto()).build()
        }

    override suspend fun listMealPlanAssignments(request: ListMealPlanAssignmentsRequest): ListMealPlanAssignmentsResponse =
        coachingCall { auth ->
            val views = requireAssignments().list(request.statusFilter.toDomain(), auth)
            ListMealPlanAssignmentsResponse.newBuilder().addAllAssignments(views.map { it.toProto() }).build()
        }

    override suspend fun listMyEntitlements(request: ListMyEntitlementsRequest): ListMyEntitlementsResponse =
        coachingCall { auth ->
            val entitlements = requireEntitlements().listMine(auth)
            ListMyEntitlementsResponse.newBuilder().addAllEntitlements(entitlements.map { it.toProto() }).build()
        }

    override suspend fun activatePurchase(request: ActivatePurchaseRequest): ActivatePurchaseResponse =
        coachingCall { auth ->
            val grant =
                requireEntitlements().activatePurchase(
                    provider = request.provider.toDomain(),
                    receipt = request.receipt,
                    targetType = request.targetType,
                    targetId = uuid(request.targetId, "target_id"),
                    auth = auth,
                )
            ActivatePurchaseResponse.newBuilder().setGrant(grant.toProto()).build()
        }

    override suspend fun listCoachingEvents(request: ListCoachingEventsRequest): ListCoachingEventsResponse =
        coachingCall { auth ->
            val service = checkNotNull(coachingEvents) { "CoachingEventService is not configured" }
            val events = service.listMine(request.limit, auth)
            ListCoachingEventsResponse.newBuilder().addAllEvents(events.map { it.toProto() }).build()
        }

    override suspend fun getAuthorStatus(request: GetAuthorStatusRequest): AuthorStatusResponse =
        coachingCall { auth -> requireAuthorStatus().status(auth).toProto() }

    override suspend fun requestTrustedAuthor(request: RequestTrustedAuthorRequest): AuthorStatusResponse =
        coachingCall { auth -> requireAuthorStatus().requestTrusted(request.message, auth).toProto() }

    // --- Продажа планов и подписка на тренера ---

    private fun requirePayments(): CoachPaymentService = checkNotNull(coachPayments) { "CoachPaymentService is not configured" }

    private fun requireIdempotencyKey(): String =
        RecipeIdentityInterceptor.feedbackKey.get()
            ?: throw Status.INVALID_ARGUMENT.withDescription("idempotency-key is required").asException()

    override suspend fun getPaymentSettings(request: GetPaymentSettingsRequest): PaymentSettingsProto =
        coachingCall { auth ->
            auth.requireUserId()
            requirePayments().settings().toProto()
        }

    override suspend fun buyMealPlan(request: BuyMealPlanRequest): BuyMealPlanResponse {
        val key = requireIdempotencyKey()
        return coachingCall { auth ->
            val purchase =
                requirePayments().buyPlan(uuid(request.planId, "plan_id"), request.provider.toDomain(), request.receipt, key, auth)
            BuyMealPlanResponse
                .newBuilder()
                .setOrder(purchase.order.toProto())
                .setPlanTitle(purchase.planTitle)
                .build()
        }
    }

    override suspend fun getCoachSubscription(request: GetCoachSubscriptionRequest): CoachSubscriptionProto =
        coachingCall { auth -> requirePayments().subscription(request.coachId, auth).toProto(request.coachId.trim()) }

    override suspend fun subscribeCoach(request: SubscribeCoachRequest): CoachSubscriptionProto {
        val key = requireIdempotencyKey()
        return coachingCall { auth ->
            requirePayments()
                .subscribe(request.coachId, request.provider.toDomain(), request.receipt, key, auth)
                .toProto(request.coachId.trim())
        }
    }

    override suspend fun setCoachSubscriptionAutoRenew(request: SetCoachSubscriptionAutoRenewRequest): CoachSubscriptionProto =
        coachingCall { auth ->
            requirePayments().setAutoRenew(request.coachId, request.autoRenew, auth).toProto(request.coachId.trim())
        }

    private fun requireAuthorStatus(): AuthorStatusService = checkNotNull(authorStatus) { "AuthorStatusService is not configured" }

    private fun AuthorStatus.toProto(): AuthorStatusResponse =
        AuthorStatusResponse
            .newBuilder()
            .setPublishedRecipes(publishedRecipes.toInt())
            .setPublishedLimit(publishedLimit)
            .setRequestState(state.name)
            .build()

    /** Общая обвязка тренерских вызовов: пользователь, диспетчер, лог-контекст и перевод ошибок в статусы. */
    private suspend fun <T> coachingCall(block: (AuthContext) -> T): T {
        val auth = currentAuthContext()
        val logging = mapOf("userId" to (auth.userId ?: "anonymous"))
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(logging)) {
            try {
                block(auth)
            } catch (failure: Exception) {
                throw mapFailure(failure).asException()
            }
        }
    }

    private fun uuid(
        value: String,
        field: String,
    ): UUID = requireNotNull(value.takeIf(uuidPattern::matches)?.let(UUID::fromString)) { "Invalid $field format" }

    private fun parseOptionalId(
        raw: String,
        field: String,
    ): UUID? {
        if (raw.isBlank()) return null
        return runCatching { UUID.fromString(raw) }
            .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid $field format").asException() }
    }

    private suspend fun requireCopyConsent(
        originId: UUID,
        auth: AuthContext,
    ) {
        val authorId = requireCatalog().authorRequiringCopyConsent(originId, auth) ?: return
        val privacy = checkNotNull(authorPrivacy) { "AuthorPrivacy is not configured" }
        val allowed =
            try {
                privacy.allowsCopy(authorId, checkNotNull(auth.userId))
            } catch (failure: StatusException) {
                throw Status.UNAVAILABLE.withDescription("Author privacy cannot be checked").asException()
            }
        if (!allowed) throw SecurityException("The author's profile is closed for copying")
    }

    private fun mapFailure(failure: Throwable): Status =
        when (failure) {
            is CancellationException -> {
                throw failure
            }

            is SecurityException -> {
                Status.PERMISSION_DENIED.withDescription(failure.message)
            }

            is PublicationLimitException -> {
                Status.RESOURCE_EXHAUSTED.withDescription(failure.message)
            }

            is NoSuchElementException -> {
                Status.NOT_FOUND.withDescription(failure.message)
            }

            is IllegalArgumentException -> {
                Status.INVALID_ARGUMENT.withDescription(failure.message)
            }

            is CoachingStateException -> {
                Status.FAILED_PRECONDITION.withDescription(failure.message)
            }

            // Одновременные запросы упёрлись в уникальный ключ: клиент может повторить вызов.
            is DataIntegrityViolationException -> {
                Status.ABORTED.withDescription("The data changed at the same time, try again")
            }

            is QuotaExceeded -> {
                Status.RESOURCE_EXHAUSTED.withDescription(failure.message)
            }

            is MenuUnavailable -> {
                Status.UNAVAILABLE.withDescription(failure.message)
            }

            else -> {
                logger.error("Recipe service call failed: {}", failure.javaClass.simpleName, failure)
                Status.INTERNAL.withDescription("Recipe service operation failed")
            }
        }

    private fun productIds(ids: List<String>): List<ProductId> {
        require(ids.size <= 50) { "At most 50 product IDs per list" }
        return ids
            .map {
                require(uuidPattern.matches(it)) { "Product IDs must be UUIDs" }
                ProductId(UUID.fromString(it).toString())
            }.distinct()
    }

    companion object {
        private val uuidPattern = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
        private const val DEFAULT_EXERCISE_PAGE = 30
    }
}

@Component
@GlobalServerInterceptor
class RecipeIdentityInterceptor : ServerInterceptor {
    override fun <ReqT, RespT> interceptCall(
        call: ServerCall<ReqT, RespT>,
        headers: Metadata,
        next: ServerCallHandler<ReqT, RespT>,
    ): ServerCall.Listener<ReqT> {
        if (call.methodDescriptor.serviceName != RecipeAiServiceGrpc.SERVICE_NAME) {
            return next.startCall(call, headers)
        }
        val session = call.attributes.get(Grpc.TRANSPORT_ATTR_SSL_SESSION)
        val peer =
            try {
                session?.peerPrincipal
            } catch (_: SSLPeerUnverifiedException) {
                null
            }
        val subject = headers.getAll(CatalogClient.userHeader)?.singleOrNull()?.takeIf { it.isNotBlank() && it.length <= 255 }
        // Заголовку dev-bypass верят только без TLS: в режиме gateway каждый клиент приходит с сертификатом.
        val devBypass = session == null && headers.get(CatalogClient.devBypassHeader) == "true"
        val trusted = devBypass || isTrustedPeer(peer, call.methodDescriptor.fullMethodName)
        if (!trusted || subject == null) {
            call.close(Status.UNAUTHENTICATED.withDescription("Authenticated gateway and identity required"), Metadata())
            return object : ServerCall.Listener<ReqT>() {}
        }

        val rolesHeader = headers.get(Metadata.Key.of("x-user-roles", Metadata.ASCII_STRING_MARSHALLER))
        val roles = parseRoles(rolesHeader)
        val authContext = AuthContext(userId = subject, roles = roles, isAuthenticated = true)

        val trace = headers.get(CatalogClient.traceHeader)?.takeIf(tracePattern::matches)
        val context =
            Context
                .current()
                .withValue(requestContext, RequestContext(UserId(subject), trace))
                .withValue(AuthContext.AUTH_CONTEXT_KEY, authContext)
                .withValue(feedbackKey, headers.getAll(idempotencyHeader)?.singleOrNull())

        return Contexts.interceptCall(context, call, headers, next)
    }

    /** Шлюз вызывает любые методы, а соседние сервисы — только проверку тренерского доступа. */
    private fun isTrustedPeer(
        peer: Principal?,
        method: String,
    ): Boolean = peer == gatewayPrincipal || (peer == servicePrincipal && method in serviceMethods)

    private fun parseRoles(rolesHeader: String?): Set<String> {
        val trimmed = decodeRolesHeader(rolesHeader?.trim().orEmpty())
        if (trimmed.isEmpty()) return setOf(AuthContext.ROLE_USER)
        return trimmed
            .removePrefix("[")
            .removeSuffix("]")
            .split(",")
            .map { it.trim().trim('"') }
            .filter { it.isNotEmpty() }
            .toSet()
            .ifEmpty { setOf(AuthContext.ROLE_USER) }
    }

    /**
     * Envoy Gateway передаёт массив ролей из `claimToHeaders` как base64 от JSON.
     * Внутренние вызовы присылают список через запятую, и он остаётся без изменений.
     */
    private fun decodeRolesHeader(header: String): String =
        runCatching { String(Base64.getDecoder().decode(header), Charsets.UTF_8) }
            .getOrNull()
            ?.takeIf { it.startsWith("[") && it.endsWith("]") }
            ?: header

    companion object {
        internal val requestContext: Context.Key<RequestContext> = Context.key("recipe-request")
        internal val feedbackKey: Context.Key<String> = Context.key("recipe-feedback-key")
        private val idempotencyHeader = Metadata.Key.of("idempotency-key", Metadata.ASCII_STRING_MARSHALLER)
        private val gatewayPrincipal = X500Principal("CN=fitassistant-envoy")

        // Общий клиентский сертификат diary-service и profile-service.
        private val servicePrincipal = X500Principal("CN=fitassistant-diary")
        private val serviceMethods = setOf(RecipeAiServiceGrpc.getCheckCoachAccessMethod().fullMethodName)
        private val tracePattern = Regex("00-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2}")
    }
}
