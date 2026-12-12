package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.formatters.AuthorNameFormatter
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeSearchCriteria
import dev.andre.nutritionist.domain.network.ConnectivityObserver
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.CatalogSearchHistoryRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.RecipeId
import kotlinx.coroutines.flow.flowOf
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeRepository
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
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class CatalogCommandsFlowHandler(
    private val catalogRepository: CatalogRepository,
    private val recipeCatalogRepository: RecipeCatalogRepository,
    private val recipeRepository: RecipeRepository,
    private val profileRepository: ProfileRepository,
    private val connectivityObserver: ConnectivityObserver,
    private val userIdProvider: UserIdProvider,
    private val dispatchers: CoroutineDispatchers,
    private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS,
    private val historyRepository: CatalogSearchHistoryRepository? = null,
    private val socialRepository: SocialRepository? = null,
    private val diaryRepository: DiaryRepository? = null,
) : CommandsFlowHandler<CatalogCommand, CatalogEvent> {

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    override fun handle(commands: Flow<CatalogCommand>): Flow<CatalogEvent> = channelFlow {
        val queryHistoryChannel = Channel<String>(Channel.CONFLATED)
        val searchChannel = Channel<CatalogCommand.SearchOnline>(Channel.UNLIMITED)
        val actionChannel = Channel<CatalogCommand>(Channel.UNLIMITED)
        val connectivityChannel = Channel<Unit>(Channel.CONFLATED)
        val favoritesChannel = Channel<Unit>(Channel.CONFLATED)
        val deviceChannel = Channel<Unit>(Channel.CONFLATED)
        val mineChannel = Channel<Unit>(Channel.CONFLATED)

        launch {
            commands.collect { cmd ->
                when (cmd) {
                    CatalogCommand.ObserveConnectivity -> connectivityChannel.trySend(Unit)
                    CatalogCommand.ObserveFavorites -> {
                        favoritesChannel.trySend(Unit)
                        deviceChannel.trySend(Unit)
                        mineChannel.trySend(Unit)
                    }
                    is CatalogCommand.SearchOnline -> searchChannel.send(cmd)
                    is CatalogCommand.RecordSearchQuery -> queryHistoryChannel.send(cmd.query)
                    CatalogCommand.LoadDailyTarget,
                    is CatalogCommand.ResolveAuthors,
                    is CatalogCommand.ToggleFavoriteProduct,
                    is CatalogCommand.ToggleFavoriteRecipe,
                    -> actionChannel.send(cmd)
                }
            }
            queryHistoryChannel.close()
            searchChannel.close()
            actionChannel.close()
            connectivityChannel.close()
            favoritesChannel.close()
            deviceChannel.close()
            mineChannel.close()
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
                        catalogRepository.observeCopiedProductIds(),
                        recipeCatalogRepository.observeMyRecipes()
                            .map { mine -> mine.mapNotNullTo(mutableSetOf()) { it.originRecipeId } },
                    ) { products, recipes, copiedProducts, copiedRecipes ->
                        CatalogEvent.Internal.FavoritesUpdated(products, recipes, copiedProducts, copiedRecipes)
                    }
                }
                .collect { send(it) }
        }

        launch {
            deviceChannel.receiveAsFlow()
                .flatMapLatest {
                    combine(
                        catalogRepository.observeDeviceProducts(),
                        recipeCatalogRepository.observeCachedRecipes(),
                    ) { products, recipes ->
                        // Рецепт без состава в каталоге не показывается, как и на сервере.
                        CatalogEvent.Internal.DeviceItemsUpdated(products, recipes.filter { it.ingredients.isNotEmpty() })
                    }
                }
                // Пустое хранилище сообщать незачем: список на экране и так пуст.
                .dropWhile { it.products.isEmpty() && it.recipes.isEmpty() }
                .collect { send(it) }
        }

        launch {
            mineChannel.receiveAsFlow()
                .flatMapLatest {
                    val diary = diaryRepository?.observeDailyRecords(0L, Long.MAX_VALUE) ?: flowOf(emptyList())
                    combine(recipeCatalogRepository.observeMyRecipes(), diary) { mine, records ->
                        fun ids(type: EntrySourceType) = records
                            .filter { it.sourceType == type }
                            .mapNotNullTo(mutableSetOf()) { record -> record.sourceId?.takeIf { it.isNotBlank() } }
                        CatalogEvent.Internal.MineUpdated(
                            myRecipes = mine,
                            diaryRecipeIds = ids(EntrySourceType.RECIPE).mapTo(mutableSetOf(), ::RecipeId),
                            diaryProductIds = ids(EntrySourceType.PRODUCT).mapTo(mutableSetOf(), ::ProductId),
                        )
                    }
                }
                .distinctUntilChanged()
                .collect { send(it) }
        }

        launch {
            queryHistoryChannel.receiveAsFlow()
                .debounce(debounceMillis)
                .collect { query ->
                    if (query.isNotBlank()) {
                        val userId = userIdProvider.getUserId()
                        if (userId != null) {
                            runCatching { historyRepository?.record(userId, query) }
                                .onFailure { if (it is CancellationException) throw it }
                        }
                    }
                }
        }

        launch {
            searchChannel.receiveAsFlow()
                .debounce { cmd -> if (cmd.forceRefresh) 0L else debounceMillis }
                .distinctUntilChanged { old, new ->
                    !new.forceRefresh && old.query == new.query && old.filterType == new.filterType &&
                        old.nutrition == new.nutrition && old.sources == new.sources
                }
                .flatMapLatest { cmd -> executeOnlineSearch(cmd) }
                .collect { send(it) }
        }

        launch {
            actionChannel.receiveAsFlow()
                .flatMapMerge { cmd ->
                    when (cmd) {
                        CatalogCommand.LoadDailyTarget -> executeLoadDailyTarget()
                        is CatalogCommand.ResolveAuthors -> executeResolveAuthors(cmd.authorIds)
                        is CatalogCommand.ToggleFavoriteProduct -> executeToggleFavoriteProduct(cmd.product)
                        is CatalogCommand.ToggleFavoriteRecipe -> executeToggleFavoriteRecipe(cmd.recipe)
                        CatalogCommand.ObserveConnectivity,
                        CatalogCommand.ObserveFavorites,
                        is CatalogCommand.SearchOnline,
                        is CatalogCommand.RecordSearchQuery,
                        -> flow { }
                    }
                }
                .collect { send(it) }
        }
    }.flowOn(dispatchers.io)

    // Имя автора не обязательно для выдачи: при ошибке карточки остаются без подписи.
    private fun executeResolveAuthors(authorIds: Set<UserId>): Flow<CatalogEvent> = flow {
        val profiles = socialRepository?.getPublicProfiles(authorIds.toList())?.getOrNull() ?: return@flow
        emit(
            CatalogEvent.Internal.AuthorsResolved(
                profiles.associate { it.userId to AuthorNameFormatter.format(it.userId, it.displayName) },
            ),
        )
    }

    private fun executeLoadDailyTarget(): Flow<CatalogEvent> = flow {
        val userId = userIdProvider.getUserId()
        val profile = userId?.let { profileRepository.observeProfile(it).firstOrNull() }
        emit(
            CatalogEvent.Internal.DailyTargetLoaded(
                targetCalories = profile?.nutritionGoal?.targetCalories ?: 2000,
                regionId = profile?.regionId,
                currentUserId = userId,
            ),
        )
    }

    private fun executeOnlineSearch(cmd: CatalogCommand.SearchOnline): Flow<CatalogEvent> = flow {
        if (!connectivityObserver.checkConnectivityNow()) {
            emit(CatalogEvent.Internal.ConnectivityChanged(false))
            return@flow
        }
        val userId = userIdProvider.getUserId()
        val regionId = userId?.let { profileRepository.observeProfile(it).firstOrNull()?.regionId }
        val sources = cmd.sources.ifEmpty { setOf(CatalogSearchSource.ALL) }
        try {
            val result = coroutineScope {
                val productsDeferred = if (cmd.filterType != CatalogFilterType.RECIPES) {
                    async {
                        runCatching {
                            sources.flatMap { source ->
                                val selection = setOf(source)
                                matchingSearchPage(
                                    matches = { it: Product -> it.matchesCatalogSources(selection, userId) },
                                ) { token ->
                                    catalogRepository.searchProducts(
                                        query = cmd.query,
                                        minCalories = cmd.nutrition.minCalories,
                                        maxCalories = cmd.nutrition.maxCalories,
                                        minProteins = cmd.nutrition.minProteins,
                                        maxProteins = cmd.nutrition.maxProteins,
                                        minFats = cmd.nutrition.minFats,
                                        maxFats = cmd.nutrition.maxFats,
                                        minCarbs = cmd.nutrition.minCarbs,
                                        maxCarbs = cmd.nutrition.maxCarbs,
                                        tags = cmd.nutrition.tags,
                                        source = source,
                                        regionId = regionId,
                                        pageSize = RESULTS_PER_SOURCE,
                                        pageToken = token.orEmpty(),
                                    ).getOrThrow()
                                }
                            }.distinctBy(Product::id)
                        }
                    }
                } else {
                    null
                }
                val recipesDeferred = if (cmd.filterType != CatalogFilterType.PRODUCTS) {
                    async {
                        runCatching {
                            sources.flatMap { source ->
                                val selection = setOf(source)
                                matchingSearchPage(
                                    matches = { it: Recipe -> it.matchesCatalogSources(selection, userId) },
                                ) { token ->
                                    val page = recipeCatalogRepository.searchPublicRecipes(
                                        RecipeSearchCriteria(
                                            query = cmd.query,
                                            nutrition = cmd.nutrition,
                                            source = source,
                                            pageSize = RESULTS_PER_SOURCE,
                                            pageToken = token,
                                        ),
                                    ).getOrThrow()
                                    page.items to page.nextPageToken
                                }
                            }.distinctBy(Recipe::id)
                        }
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

                val products = productsRes?.getOrNull().orEmpty()
                val recipes = recipesRes?.getOrNull().orEmpty()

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
                    val priceItems = if (products.isNotEmpty()) {
                        catalogRepository.getAveragePriceItems(products.map(Product::id), regionId = regionId)
                            .getOrElse { error ->
                                if (error is CancellationException) throw error
                                emptyMap()
                            }
                    } else {
                        emptyMap()
                    }
                    val priceMap: Map<ProductId, Money> = priceItems.mapValues { (_, price) -> price.amount }
                    CatalogEvent.Internal.OnlineLoaded(
                        query = cmd.query,
                        products = products,
                        recipes = recipes,
                        averagePrices = priceMap,
                        averagePriceItems = priceItems,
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

    private suspend fun <T> matchingSearchPage(
        matches: (T) -> Boolean,
        load: suspend (pageToken: String?) -> Pair<List<T>, String?>,
    ): List<T> {
        val items = mutableListOf<T>()
        val seenTokens = mutableSetOf<String>()
        // mutable by design: each request uses the previous page's cursor.
        var token: String? = null
        do {
            val (page, next) = load(token)
            items += page.filter(matches)
            token = next?.takeIf { it.isNotBlank() && seenTokens.add(it) }
        } while (items.size < RESULTS_PER_SOURCE && token != null)
        return items.take(RESULTS_PER_SOURCE)
    }

    private fun executeToggleFavoriteProduct(product: Product): Flow<CatalogEvent> = flow {
        val regionId = userIdProvider.getUserId()
            ?.let { profileRepository.observeProfile(it).firstOrNull() }
            ?.regionId
        val fullProduct = if (product.description == null && connectivityObserver.isConnected.value) {
            catalogRepository.getProduct(product.id, regionId).getOrDefault(product)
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

    companion object {
        const val DEFAULT_DEBOUNCE_MILLIS: Long = 300L
        private const val RESULTS_PER_SOURCE = 30
    }
}
