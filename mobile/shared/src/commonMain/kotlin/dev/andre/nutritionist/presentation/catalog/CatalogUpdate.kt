package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter

class CatalogUpdate : DslUpdate<CatalogState, CatalogEvent, CatalogCommand, CatalogNews>() {

    override fun NextBuilder<CatalogState, CatalogCommand, CatalogNews>.update(event: CatalogEvent) {
        when (event) {
            is CatalogEvent.Ui.Init -> {
                val effectiveFilterType = when (event.mode) {
                    CatalogLaunchMode.PickIngredient -> CatalogFilterType.PRODUCTS
                    CatalogLaunchMode.Browse,
                    is CatalogLaunchMode.PickForDiary,
                    is CatalogLaunchMode.PickForPlan,
                    -> CatalogFilterType.ALL
                }
                val initialContent = when (event.initialTab) {
                    CatalogTab.ALL_DISHES -> if (state.isOnline) {
                        CatalogState.Content.Loading
                    } else {
                        CatalogState.Content.Offline
                    }
                    CatalogTab.FAVORITES,
                    CatalogTab.MINE,
                    -> evaluateLocalFavoritesContent(
                        products = state.localProducts(event.initialTab),
                        recipes = state.localRecipes(event.initialTab),
                        query = state.query,
                        filterType = effectiveFilterType,
                        mealFilter = state.mealFilter,
                    )
                }
                state {
                    copy(
                        mode = event.mode,
                        activeTab = event.initialTab,
                        filterType = effectiveFilterType,
                        selectedTypes = if (effectiveFilterType == CatalogFilterType.PRODUCTS) setOf(effectiveFilterType) else emptySet(),
                        content = initialContent,
                    )
                }
                commands(
                    CatalogCommand.ObserveConnectivity,
                    CatalogCommand.ObserveFavorites,
                    CatalogCommand.LoadDailyTarget,
                )
                if (event.initialTab == CatalogTab.ALL_DISHES && state.isOnline) {
                    commands(
                        CatalogCommand.SearchOnline(
                            nutrition = state.nutritionFilter,
                            sources = state.sources,
                            query = state.query.trim(),
                            filterType = effectiveFilterType,
                            forceRefresh = true,
                        ),
                    )
                }
            }

            is CatalogEvent.Ui.TabSelected -> {
                if (state.activeTab == event.tab) return
                when (event.tab) {
                    CatalogTab.ALL_DISHES -> {
                        if (!state.isOnline) {
                            state {
                                copy(
                                    activeTab = CatalogTab.ALL_DISHES,
                                    content = CatalogState.Content.Offline,
                                )
                            }
                        } else {
                            state {
                                copy(
                                    activeTab = CatalogTab.ALL_DISHES,
                                    content = CatalogState.Content.Loading,
                                )
                            }
                            commands(
                                CatalogCommand.SearchOnline(
                                    nutrition = state.nutritionFilter,
                                    sources = state.sources,
                                    query = state.query.trim(),
                                    filterType = state.filterType,
                                    forceRefresh = true,
                                ),
                            )
                        }
                    }

                    CatalogTab.FAVORITES,
                    CatalogTab.MINE,
                    -> {
                        state {
                            copy(
                                activeTab = event.tab,
                                content = evaluateLocalFavoritesContent(
                                    products = localProducts(event.tab),
                                    recipes = localRecipes(event.tab),
                                    query = query,
                                    filterType = filterType,
                                    mealFilter = mealFilter,
                                ),
                            )
                        }
                    }
                }
            }

            CatalogEvent.Ui.SwitchToFavoritesClicked -> {
                state {
                    copy(
                        activeTab = CatalogTab.FAVORITES,
                        content = evaluateLocalFavoritesContent(
                            products = favoriteProducts,
                            recipes = favoriteRecipes,
                            query = query,
                            filterType = filterType,
                            mealFilter = mealFilter,
                        ),
                    )
                }
            }

            is CatalogEvent.Ui.QueryChanged -> {
                commands(CatalogCommand.RecordSearchQuery(event.query))
                when (state.activeTab) {
                    CatalogTab.ALL_DISHES -> {
                        if (!state.isOnline) {
                            state { copy(query = event.query, content = CatalogState.Content.Offline) }
                        } else {
                            state { copy(query = event.query, content = CatalogState.Content.Loading) }
                            commands(
                                CatalogCommand.SearchOnline(
                                    nutrition = state.nutritionFilter,
                                    sources = state.sources,
                                    query = event.query.trim(),
                                    filterType = state.filterType,
                                ),
                            )
                        }
                    }

                    CatalogTab.FAVORITES,
                    CatalogTab.MINE,
                    -> {
                        state {
                            copy(
                                query = event.query,
                                content = evaluateLocalFavoritesContent(
                                    products = localProducts(),
                                    recipes = localRecipes(),
                                    query = event.query,
                                    filterType = filterType,
                                    mealFilter = mealFilter,
                                ),
                            )
                        }
                    }
                }
            }

            CatalogEvent.Ui.ClearQuery -> {
                commands(CatalogCommand.RecordSearchQuery(""))
                updateQueryAndRefresh("")
            }

            CatalogEvent.Ui.OpenFilters -> state {
                copy(
                    filterSheet = CatalogFilterSheet.Editing(
                        values = nutritionFilter.toFilterInputs(),
                        tags = nutritionFilter.tags,
                    ),
                )
            }

            CatalogEvent.Ui.CloseFilters -> state { copy(filterSheet = CatalogFilterSheet.Closed) }

            is CatalogEvent.Ui.NutritionInputChanged -> {
                val editing = state.filterSheet as? CatalogFilterSheet.Editing ?: return
                state { copy(filterSheet = editing.copy(values = editing.values + (event.field to event.value), invalid = false)) }
            }

            is CatalogEvent.Ui.DietTagFilterToggled -> {
                val editing = state.filterSheet as? CatalogFilterSheet.Editing ?: return
                val tags = if (event.tag in editing.tags) editing.tags - event.tag else editing.tags + event.tag
                state { copy(filterSheet = editing.copy(tags = tags)) }
            }

            CatalogEvent.Ui.ClearNutritionFilters -> {
                // «Сбросить» очищает всю шторку: границы и отметки до «Показать», вид и источники — сразу.
                val keepsTypes = state.mode == CatalogLaunchMode.PickIngredient
                val next = state.copy(
                    filterSheet = CatalogFilterSheet.Editing(emptyMap()),
                    selectedTypes = if (keepsTypes) state.selectedTypes else emptySet(),
                    filterType = if (keepsTypes) state.filterType else CatalogFilterType.ALL,
                    sources = emptySet(),
                )
                val changed = next.selectedTypes != state.selectedTypes || next.sources != state.sources
                state { next }
                if (changed) refreshAdvancedSearch(next)
            }

            CatalogEvent.Ui.ApplyNutritionFilters -> {
                val editing = state.filterSheet as? CatalogFilterSheet.Editing ?: return
                val filter = editing.values.toNutritionFilterOrNull()?.copy(tags = editing.tags)
                if (filter == null) {
                    state { copy(filterSheet = editing.copy(invalid = true)) }
                } else {
                    state { copy(filterSheet = CatalogFilterSheet.Closed, nutritionFilter = filter) }
                    refreshAdvancedSearch(state.copy(nutritionFilter = filter))
                }
            }

            is CatalogEvent.Ui.SourceSelected -> {
                val selected = when {
                    event.source == CatalogSearchSource.ALL -> emptySet()
                    event.source in state.sources -> state.sources - event.source
                    else -> state.sources + event.source
                }
                val next = state.copy(sources = selected)
                state { next }
                refreshAdvancedSearch(next)
            }

            is CatalogEvent.Ui.FilterTypeSelected -> {
                if (state.mode == CatalogLaunchMode.PickIngredient) return
                val selected = when {
                    event.filterType == CatalogFilterType.ALL -> emptySet()
                    event.filterType in state.selectedTypes -> state.selectedTypes - event.filterType
                    else -> state.selectedTypes + event.filterType
                }
                val next = state.copy(
                    selectedTypes = selected,
                    filterType = selected.singleOrNull() ?: CatalogFilterType.ALL,
                )
                state { next }
                refreshAdvancedSearch(next)
            }

            is CatalogEvent.Ui.FilterTypeChosen -> {
                if (state.mode == CatalogLaunchMode.PickIngredient) return
                val selected = when (event.filterType) {
                    CatalogFilterType.ALL -> emptySet()
                    CatalogFilterType.RECIPES,
                    CatalogFilterType.PRODUCTS,
                    -> setOf(event.filterType)
                }
                if (selected == state.selectedTypes) return
                val next = state.copy(selectedTypes = selected, filterType = event.filterType)
                state { next }
                refreshAdvancedSearch(next)
            }

            is CatalogEvent.Ui.MealFilterSelected -> {
                state {
                    val nextContent = when (activeTab) {
                        CatalogTab.ALL_DISHES -> evaluateOnlineContent(
                            products = onlineProducts,
                            recipes = onlineRecipes,
                            isOnline = isOnline,
                            filterType = filterType,
                            mealFilter = event.mealFilter,
                        )
                        CatalogTab.FAVORITES,
                        CatalogTab.MINE,
                        -> evaluateLocalFavoritesContent(
                            products = localProducts(),
                            recipes = localRecipes(),
                            query = query,
                            filterType = filterType,
                            mealFilter = event.mealFilter,
                        )
                    }
                    copy(mealFilter = event.mealFilter, content = nextContent)
                }
            }

            is CatalogEvent.Ui.ItemClicked -> {
                handleItemClick(event.id, event.kind)
            }

            is CatalogEvent.Ui.ToggleFavorite -> {
                when (event.kind) {
                    CatalogItemKind.PRODUCT -> {
                        val productId = ProductId(event.id)
                        val product = state.onlineProducts.firstOrNull { it.id == productId }
                            ?: state.offlineProducts.firstOrNull { it.id == productId }
                            ?: state.mineProducts.firstOrNull { it.id == productId }
                        if (product != null) {
                            commands(CatalogCommand.ToggleFavoriteProduct(product))
                        }
                    }

                    CatalogItemKind.RECIPE -> {
                        val recipeId = RecipeId(event.id)
                        val recipe = state.onlineRecipes.firstOrNull { it.id == recipeId }
                            ?: state.offlineRecipes.firstOrNull { it.id == recipeId }
                            ?: state.mineRecipes.firstOrNull { it.id == recipeId }
                        if (recipe != null) {
                            commands(CatalogCommand.ToggleFavoriteRecipe(recipe))
                        }
                    }
                }
            }

            CatalogEvent.Ui.Retry -> {
                if (state.activeTab == CatalogTab.ALL_DISHES) {
                    if (!state.isOnline) {
                        state { copy(content = CatalogState.Content.Offline) }
                    } else {
                        state { copy(content = CatalogState.Content.Loading) }
                        commands(
                            CatalogCommand.SearchOnline(
                                nutrition = state.nutritionFilter,
                                sources = state.sources,
                                query = state.query.trim(),
                                filterType = state.filterType,
                                forceRefresh = true,
                            ),
                        )
                    }
                }
            }

            is CatalogEvent.Internal.ConnectivityChanged -> {
                val becameOnline = !state.isOnline && event.isConnected
                val becameOffline = !event.isConnected
                state {
                    val updatedContent = if (activeTab == CatalogTab.ALL_DISHES) {
                        when {
                            becameOffline -> CatalogState.Content.Offline
                            becameOnline -> CatalogState.Content.Loading
                            else -> content
                        }
                    } else {
                        content
                    }
                    copy(isOnline = event.isConnected, content = updatedContent)
                }
                if (becameOnline && state.activeTab == CatalogTab.ALL_DISHES) {
                    commands(
                        CatalogCommand.SearchOnline(
                            nutrition = state.nutritionFilter,
                            sources = state.sources,
                            query = state.query.trim(),
                            filterType = state.filterType,
                            forceRefresh = true,
                        ),
                    )
                }
            }

            is CatalogEvent.Internal.DailyTargetLoaded -> {
                state {
                    copy(
                        dailyTargetCalories = event.targetCalories.coerceAtLeast(1),
                        userRegionId = event.regionId,
                        currentUserId = event.currentUserId,
                    )
                }
            }

            is CatalogEvent.Internal.OnlineLoaded -> {
                val unknownAuthors = (event.recipes.mapNotNull { it.authorId } + event.products.mapNotNull { it.authorId })
                    .filter { it.raw.isNotBlank() && it != state.currentUserId && it !in state.authorNames }
                    .toSet()
                if (unknownAuthors.isNotEmpty()) commands(CatalogCommand.ResolveAuthors(unknownAuthors))
                if (state.activeTab != CatalogTab.ALL_DISHES) {
                    state {
                        copy(
                            onlineProducts = event.products,
                            onlineRecipes = event.recipes,
                            averagePrices = averagePrices + event.averagePrices,
                            averagePriceItems = averagePriceItems + event.averagePriceItems,
                        )
                    }
                    return
                }
                if (!state.isOnline) {
                    state { copy(content = CatalogState.Content.Offline) }
                    return
                }
                if (state.query.trim() != event.query) return
                state {
                    val nextContent = evaluateOnlineContent(
                        products = event.products,
                        recipes = event.recipes,
                        isOnline = isOnline,
                        filterType = filterType,
                        mealFilter = mealFilter,
                    )
                    copy(
                        onlineProducts = event.products,
                        onlineRecipes = event.recipes,
                        averagePrices = averagePrices + event.averagePrices,
                        averagePriceItems = averagePriceItems + event.averagePriceItems,
                        content = nextContent,
                    )
                }
            }

            is CatalogEvent.Ui.AuthorClicked -> news(CatalogNews.NavigateToAuthor(event.authorId))

            is CatalogEvent.Internal.AuthorsResolved -> state { copy(authorNames = authorNames + event.names) }

            is CatalogEvent.Internal.OnlineLoadFailed -> {
                if (state.activeTab != CatalogTab.ALL_DISHES) return
                // Без связи вместо ошибки показывается сохранённое на устройстве.
                val nextContent = if (!state.isOnline || event.error is DomainError.NetworkUnavailable) {
                    CatalogState.Content.Offline
                } else {
                    val saved = "Сохранённые блюда открываются во вкладке «Избранное»"
                    CatalogState.Content.Error(
                        ErrorMessageFormatter.format(event.error, "Не удалось загрузить каталог. $saved"),
                    )
                }
                state { copy(content = nextContent) }
            }

            is CatalogEvent.Internal.DeviceItemsUpdated ->
                state { copy(deviceProducts = event.products, deviceRecipes = event.recipes).withLocalContent() }

            is CatalogEvent.Internal.FavoritesUpdated -> {
                state {
                    copy(
                        favoriteProducts = event.products,
                        favoriteRecipes = event.recipes,
                        favoriteProductIds = event.products.mapTo(mutableSetOf()) { it.id },
                        copiedProductIds = event.copiedProductIds,
                        copiedRecipeIds = event.copiedRecipeIds,
                        favoriteRecipeIds = event.recipes.mapTo(mutableSetOf()) { it.id },
                    ).withLocalContent()
                }
            }

            is CatalogEvent.Internal.MineUpdated -> state {
                copy(
                    myRecipes = event.myRecipes,
                    diaryRecipeIds = event.diaryRecipeIds,
                    diaryProductIds = event.diaryProductIds,
                ).withLocalContent()
            }

            is CatalogEvent.Internal.ActionFailed -> {
                val message = ErrorMessageFormatter.format(event.error, "Не удалось выполнить действие")
                news(CatalogNews.ShowSnackbar(message))
            }
        }
    }

    private fun NextBuilder<CatalogState, CatalogCommand, CatalogNews>.updateQueryAndRefresh(newQuery: String) {
        when (state.activeTab) {
            CatalogTab.ALL_DISHES -> {
                if (!state.isOnline) {
                    state { copy(query = newQuery, content = CatalogState.Content.Offline) }
                } else {
                    state { copy(query = newQuery, content = CatalogState.Content.Loading) }
                    commands(
                        CatalogCommand.SearchOnline(
                            nutrition = state.nutritionFilter,
                            sources = state.sources,
                            query = newQuery.trim(),
                            filterType = state.filterType,
                            forceRefresh = true,
                        ),
                    )
                }
            }

            CatalogTab.FAVORITES,
            CatalogTab.MINE,
            -> {
                state {
                    copy(
                        query = newQuery,
                        content = evaluateLocalFavoritesContent(
                            products = localProducts(),
                            recipes = localRecipes(),
                            query = newQuery,
                            filterType = filterType,
                            mealFilter = mealFilter,
                        ),
                    )
                }
            }
        }
    }

    /** Вкладка, собранная на устройстве, пересчитывается при каждом изменении сохранённого. */
    private fun CatalogState.withLocalContent(): CatalogState =
        if (!isLocalTab) {
            this
        } else {
            copy(
                content = evaluateLocalFavoritesContent(
                    products = localProducts(),
                    recipes = localRecipes(),
                    query = query,
                    filterType = filterType,
                    mealFilter = mealFilter,
                ),
            )
        }

    private fun NextBuilder<CatalogState, CatalogCommand, CatalogNews>.refreshAdvancedSearch(next: CatalogState) {
        if (next.isLocalTab) {
            state {
                copy(content = evaluateLocalFavoritesContent(
                    products = next.localProducts(),
                    recipes = next.localRecipes(),
                    query = next.query,
                    filterType = next.filterType,
                    mealFilter = next.mealFilter,
                ))
            }
            return
        }
        if (!next.isOnline) return
        state { copy(content = CatalogState.Content.Loading) }
        commands(CatalogCommand.SearchOnline(
            query = next.query.trim(),
            filterType = next.filterType,
            forceRefresh = true,
            nutrition = next.nutritionFilter,
            sources = next.sources,
        ))
    }

    private fun NextBuilder<CatalogState, CatalogCommand, CatalogNews>.handleItemClick(
        id: String,
        kind: CatalogItemKind,
    ) {
        when (val launchMode = state.mode) {
            CatalogLaunchMode.Browse -> {
                // Правка доступна из «Избранного» и «Моих»; карточка из поиска, в том числе без связи, только открывается.
                val isEditable = state.isLocalTab
                when (kind) {
                    CatalogItemKind.PRODUCT ->
                        news(CatalogNews.NavigateToProductDetail(ProductId(id), isEditable = isEditable))
                    CatalogItemKind.RECIPE ->
                        news(CatalogNews.NavigateToRecipeDetail(RecipeId(id), isEditable = isEditable))
                }
            }

            is CatalogLaunchMode.PickForDiary ->
                openForPick(id, kind, launchMode.mealType, launchMode.dateEpochMs)

            is CatalogLaunchMode.PickForPlan -> openForPick(id, kind, launchMode.mealType, dateEpochMs = 0L)

            CatalogLaunchMode.PickIngredient -> {
                if (kind == CatalogItemKind.PRODUCT) {
                    val product = findProduct(ProductId(id)) ?: return
                    news(CatalogNews.IngredientPicked(product))
                }
            }
        }
    }

    private fun NextBuilder<CatalogState, CatalogCommand, CatalogNews>.openForPick(
        id: String,
        kind: CatalogItemKind,
        mealType: MealType,
        dateEpochMs: Long,
    ) {
        when (kind) {
            CatalogItemKind.PRODUCT -> {
                val product = findProduct(ProductId(id)) ?: return
                news(
                    CatalogNews.NavigateToProductDetail(
                        productId = product.id,
                        isEditable = false,
                        mealType = mealType,
                        dateEpochMs = dateEpochMs,
                    ),
                )
            }
            CatalogItemKind.RECIPE -> {
                val recipe = findRecipe(RecipeId(id)) ?: return
                news(
                    CatalogNews.NavigateToRecipeDetail(
                        recipeId = recipe.id,
                        isEditable = false,
                        mealType = mealType,
                        dateEpochMs = dateEpochMs,
                    ),
                )
            }
        }
    }

    private fun NextBuilder<CatalogState, CatalogCommand, CatalogNews>.findProduct(id: ProductId): Product? =
        if (state.isLocalTab || state.showsDeviceItems) {
            state.localProducts().firstOrNull { it.id == id }
                ?: state.offlineProducts.firstOrNull { it.id == id }
                ?: state.onlineProducts.firstOrNull { it.id == id }
        } else {
            state.onlineProducts.firstOrNull { it.id == id }
                ?: state.offlineProducts.firstOrNull { it.id == id }
        }

    private fun NextBuilder<CatalogState, CatalogCommand, CatalogNews>.findRecipe(id: RecipeId): Recipe? =
        if (state.isLocalTab || state.showsDeviceItems) {
            state.localRecipes().firstOrNull { it.id == id }
                ?: state.offlineRecipes.firstOrNull { it.id == id }
                ?: state.onlineRecipes.firstOrNull { it.id == id }
        } else {
            state.onlineRecipes.firstOrNull { it.id == id }
                ?: state.offlineRecipes.firstOrNull { it.id == id }
        }

    private fun evaluateOnlineContent(
        products: List<Product>,
        recipes: List<Recipe>,
        isOnline: Boolean,
        filterType: CatalogFilterType,
        mealFilter: CatalogMealFilter,
    ): CatalogState.Content {
        if (!isOnline) return CatalogState.Content.Offline
        val hasItems = CatalogUiStateMapper.filterCatalogItems(
            products = products,
            recipes = recipes,
            query = "",
            filterType = filterType,
            mealFilter = mealFilter,
        ).hasAny
        return if (hasItems) CatalogState.Content.Success else CatalogState.Content.Empty
    }

    private fun evaluateLocalFavoritesContent(
        products: List<Product>,
        recipes: List<Recipe>,
        query: String,
        filterType: CatalogFilterType,
        mealFilter: CatalogMealFilter,
    ): CatalogState.Content {
        val hasItems = CatalogUiStateMapper.filterCatalogItems(
            products = products,
            recipes = recipes,
            query = query,
            filterType = filterType,
            mealFilter = mealFilter,
        ).hasAny
        return if (hasItems) CatalogState.Content.Success else CatalogState.Content.Empty
    }
}
