package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.calculator.NutritionCalculator
import dev.andre.nutritionist.domain.calculator.RecipeNutritionCalculator
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeSearchCriteria
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.network.ConnectivityObserver
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeRepository
import dev.andre.nutritionist.domain.usecase.LogRecipeToDiaryUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

class CatalogCommandsFlowHandler(
    private val catalogRepository: CatalogRepository,
    private val recipeCatalogRepository: RecipeCatalogRepository,
    private val recipeRepository: RecipeRepository,
    private val diaryRepository: DiaryRepository,
    private val profileRepository: ProfileRepository,
    private val logRecipeToDiaryUseCase: LogRecipeToDiaryUseCase,
    private val connectivityObserver: ConnectivityObserver,
    private val userIdProvider: UserIdProvider,
    private val dispatchers: CoroutineDispatchers,
    private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS,
    private val nowProvider: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
) : CommandsFlowHandler<CatalogCommand, CatalogEvent> {

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    override fun handle(commands: Flow<CatalogCommand>): Flow<CatalogEvent> = channelFlow {
        val searchChannel = Channel<CatalogCommand.SearchOnline>(Channel.UNLIMITED)
        val actionChannel = Channel<CatalogCommand>(Channel.UNLIMITED)
        val connectivityChannel = Channel<Unit>(Channel.CONFLATED)
        val favoritesChannel = Channel<Unit>(Channel.CONFLATED)

        launch {
            commands.collect { cmd ->
                when (cmd) {
                    CatalogCommand.ObserveConnectivity -> connectivityChannel.trySend(Unit)
                    CatalogCommand.ObserveFavorites -> favoritesChannel.trySend(Unit)
                    is CatalogCommand.SearchOnline -> searchChannel.send(cmd)
                    CatalogCommand.LoadDailyTarget,
                    is CatalogCommand.ToggleFavoriteProduct,
                    is CatalogCommand.ToggleFavoriteRecipe,
                    is CatalogCommand.AddProductToDiary,
                    is CatalogCommand.AddRecipeToDiary,
                    -> actionChannel.send(cmd)
                }
            }
            searchChannel.close()
            actionChannel.close()
            connectivityChannel.close()
            favoritesChannel.close()
        }

        launch {
            connectivityChannel.receiveAsFlow()
                .flatMapLatest { connectivityObserver.isConnected }
                .collect { connected ->
                    send(CatalogEvent.Internal.ConnectivityChanged(connected))
                }
        }

        launch {
            favoritesChannel.receiveAsFlow()
                .flatMapLatest {
                    combine(
                        catalogRepository.observeFavoriteProducts(),
                        recipeRepository.observeSavedRecipes(),
                    ) { products, recipes ->
                        CatalogEvent.Internal.FavoritesUpdated(products = products, recipes = recipes)
                    }
                }
                .collect { send(it) }
        }

        launch {
            searchChannel.receiveAsFlow()
                .debounce { cmd -> if (cmd.forceRefresh) 0L else debounceMillis }
                .distinctUntilChanged { old, new ->
                    !new.forceRefresh && old.query == new.query && old.filterType == new.filterType
                }
                .flatMapLatest { cmd -> executeOnlineSearch(cmd) }
                .collect { send(it) }
        }

        launch {
            actionChannel.receiveAsFlow()
                .flatMapMerge { cmd ->
                    when (cmd) {
                        CatalogCommand.LoadDailyTarget -> executeLoadDailyTarget()
                        is CatalogCommand.ToggleFavoriteProduct -> executeToggleFavoriteProduct(cmd.product)
                        is CatalogCommand.ToggleFavoriteRecipe -> executeToggleFavoriteRecipe(cmd.recipe)
                        is CatalogCommand.AddProductToDiary -> executeAddProduct(cmd)
                        is CatalogCommand.AddRecipeToDiary -> executeAddRecipe(cmd)
                        CatalogCommand.ObserveConnectivity,
                        CatalogCommand.ObserveFavorites,
                        is CatalogCommand.SearchOnline,
                        -> flow { }
                    }
                }
                .collect { send(it) }
        }
    }.flowOn(dispatchers.io)

    private fun executeLoadDailyTarget(): Flow<CatalogEvent> = flow {
        val userId = userIdProvider.getUserId()
        val target = userId
            ?.let { profileRepository.observeProfile(it).firstOrNull() }
            ?.nutritionGoal
            ?.targetCalories
            ?: return@flow
        emit(CatalogEvent.Internal.DailyTargetLoaded(target))
    }

    private fun executeOnlineSearch(cmd: CatalogCommand.SearchOnline): Flow<CatalogEvent> = flow {
        if (!connectivityObserver.checkConnectivityNow()) {
            emit(CatalogEvent.Internal.ConnectivityChanged(false))
            return@flow
        }
        try {
            val result = coroutineScope {
                val productsDeferred = if (cmd.filterType != CatalogFilterType.RECIPES) {
                    async {
                        catalogRepository.searchProducts(
                            query = cmd.query,
                            pageSize = 30,
                        )
                    }
                } else {
                    null
                }
                val recipesDeferred = if (cmd.filterType != CatalogFilterType.PRODUCTS) {
                    async {
                        recipeCatalogRepository.searchPublicRecipes(
                            RecipeSearchCriteria(
                                query = cmd.query,
                                pageSize = 30,
                            ),
                        )
                    }
                } else {
                    null
                }

                val productsRes = productsDeferred?.await()
                val recipesRes = recipesDeferred?.await()

                val productsErr = productsRes?.exceptionOrNull()
                val recipesErr = recipesRes?.exceptionOrNull()
                if (productsErr is CancellationException) throw productsErr
                if (recipesErr is CancellationException) throw recipesErr

                val products = productsRes?.getOrNull()?.first.orEmpty()
                val recipes = recipesRes?.getOrNull()?.items.orEmpty()

                val shouldFail = when (cmd.filterType) {
                    CatalogFilterType.ALL -> productsErr != null && recipesErr != null
                    CatalogFilterType.PRODUCTS -> productsErr != null
                    CatalogFilterType.RECIPES -> recipesErr != null
                }
                if (shouldFail) {
                    if (!connectivityObserver.checkConnectivityNow()) {
                        CatalogEvent.Internal.ConnectivityChanged(false)
                    } else {
                        val primaryErr = productsErr ?: recipesErr ?: IllegalStateException("Search failed")
                        CatalogEvent.Internal.OnlineLoadFailed(primaryErr)
                    }
                } else {
                    val priceMap = if (products.isNotEmpty()) {
                        catalogRepository.getAveragePrices(products.map(Product::id))
                            .getOrElse { error ->
                                if (error is CancellationException) throw error
                                emptyMap()
                            }
                    } else {
                        emptyMap()
                    }
                    CatalogEvent.Internal.OnlineLoaded(
                        query = cmd.query,
                        products = products,
                        recipes = recipes,
                        averagePrices = priceMap,
                    )
                }
            }
            emit(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (!connectivityObserver.checkConnectivityNow()) {
                emit(CatalogEvent.Internal.ConnectivityChanged(false))
            } else {
                emit(CatalogEvent.Internal.OnlineLoadFailed(e))
            }
        }
    }

    private fun executeToggleFavoriteProduct(product: Product): Flow<CatalogEvent> = flow {
        val fullProduct = if (product.description == null && connectivityObserver.isConnected.value) {
            catalogRepository.getProduct(product.id).getOrDefault(product)
        } else {
            product
        }
        catalogRepository.toggleFavoriteProduct(fullProduct).onFailure { error ->
            if (error is CancellationException) throw error
            emit(CatalogEvent.Internal.ActionFailed(error))
        }
    }

    private fun executeToggleFavoriteRecipe(recipe: Recipe): Flow<CatalogEvent> = flow {
        val fullRecipe = if (recipe.ingredients.isEmpty() && connectivityObserver.isConnected.value) {
            recipeCatalogRepository.getRecipeById(recipe.id).getOrDefault(recipe)
        } else {
            recipe
        }
        recipeRepository.toggleFavoriteRecipe(fullRecipe).onFailure { error ->
            if (error is CancellationException) throw error
            emit(CatalogEvent.Internal.ActionFailed(error))
        }
    }

    private fun executeAddProduct(cmd: CatalogCommand.AddProductToDiary): Flow<CatalogEvent> = flow {
        val product = cmd.product
        val defaultWeightGrams = DEFAULT_PRODUCT_WEIGHT_GRAMS
        val portionNutrition = NutritionCalculator.calculatePortion(
            nutritionPer100g = product.nutritionPer100g,
            weightGrams = defaultWeightGrams,
        )
        val unitPrice = product.prices.firstOrNull()?.price?.amount
            ?: catalogRepository.getAveragePrices(listOf(product.id))
                .getOrNull()
                ?.get(product.id)

        val record = MealRecord(
            id = MealRecordId.generate(),
            mealType = cmd.mealType,
            recordedAt = resolveRecordedAt(cmd.dateEpochMs),
            sourceType = EntrySourceType.PRODUCT,
            sourceId = product.id.raw,
            nameSnapshot = product.name,
            weightGrams = defaultWeightGrams,
            nutrition = portionNutrition,
            cost = unitPrice,
            idempotencyKey = IdempotencyKey.generate(),
            syncStatus = SyncStatus.PENDING,
        )

        diaryRepository.addEntry(record)
            .onSuccess { saved -> emit(CatalogEvent.Internal.AddedToDiary(saved)) }
            .onFailure { error ->
                if (error is CancellationException) throw error
                emit(CatalogEvent.Internal.ActionFailed(error))
            }
    }

    private fun executeAddRecipe(cmd: CatalogCommand.AddRecipeToDiary): Flow<CatalogEvent> = flow {
        val recipe = cmd.recipe
        val totalWeight = if (recipe.totalWeightGrams > 0.0) {
            recipe.totalWeightGrams
        } else {
            RecipeNutritionCalculator.calculateSummary(recipe.ingredients).totalWeightGrams
        }
        val portionWeightGrams = if (totalWeight > 0.0 && recipe.servingsCount > 0) {
            totalWeight / recipe.servingsCount.toDouble()
        } else {
            DEFAULT_PRODUCT_WEIGHT_GRAMS
        }

        logRecipeToDiaryUseCase(
            recipe = recipe,
            weightGrams = portionWeightGrams,
            mealType = cmd.mealType,
            recordedAt = resolveRecordedAt(cmd.dateEpochMs),
        )
            .onSuccess { saved -> emit(CatalogEvent.Internal.AddedToDiary(saved)) }
            .onFailure { error ->
                if (error is CancellationException) throw error
                emit(CatalogEvent.Internal.ActionFailed(error))
            }
    }

    private fun resolveRecordedAt(dateEpochMs: Long): Instant {
        val nowInstant = Instant.fromEpochMilliseconds(nowProvider())
        if (dateEpochMs <= 0L) return nowInstant
        val targetDate = Instant.fromEpochMilliseconds(dateEpochMs).toLocalDateTime(timeZone).date
        val nowDateTime = nowInstant.toLocalDateTime(timeZone)
        if (targetDate == nowDateTime.date) return nowInstant
        return Instant.fromEpochMilliseconds(dateEpochMs + NOON_OFFSET_MILLIS)
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MILLIS: Long = 300L
        const val DEFAULT_PRODUCT_WEIGHT_GRAMS: Double = 100.0
        private const val NOON_OFFSET_MILLIS: Long = 12L * 3_600_000L
    }
}
