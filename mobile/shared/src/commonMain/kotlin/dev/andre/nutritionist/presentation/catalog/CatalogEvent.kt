package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.UserId

sealed interface CatalogEvent {

    sealed interface Ui : CatalogEvent {
        data class Init(
            val mode: CatalogLaunchMode = CatalogLaunchMode.Browse,
            val initialTab: CatalogTab = CatalogTab.ALL_DISHES,
        ) : Ui

        data class TabSelected(val tab: CatalogTab) : Ui
        data object SwitchToFavoritesClicked : Ui
        data class QueryChanged(val query: String) : Ui
        data object ClearQuery : Ui
        data object OpenFilters : Ui
        data object CloseFilters : Ui
        data object ApplyNutritionFilters : Ui
        data object ClearNutritionFilters : Ui
        data class DietTagFilterToggled(val tag: DietTag) : Ui
        data class NutritionInputChanged(val field: CatalogNutritionField, val value: String) : Ui
        data class SourceSelected(val source: CatalogSearchSource) : Ui
        data class FilterTypeSelected(val filterType: CatalogFilterType) : Ui

        /** Переключатель «Всё | Рецепты | Продукты» в фильтрах: выбирает ровно один вид. */
        data class FilterTypeChosen(val filterType: CatalogFilterType) : Ui
        data class MealFilterSelected(val mealFilter: CatalogMealFilter) : Ui
        data class AuthorClicked(val authorId: UserId) : Ui
        data class ItemClicked(
            val id: String,
            val kind: CatalogItemKind,
        ) : Ui

        data class ToggleFavorite(
            val id: String,
            val kind: CatalogItemKind,
        ) : Ui

        data object Retry : Ui
    }

    sealed interface Internal : CatalogEvent {
        data class ConnectivityChanged(val isConnected: Boolean) : Internal
        data class DailyTargetLoaded(
            val targetCalories: Int,
            val regionId: RegionId? = null,
            val currentUserId: UserId? = null,
        ) : Internal

        data class OnlineLoaded(
            val query: String,
            val products: List<Product>,
            val recipes: List<Recipe>,
            val averagePrices: Map<ProductId, Money>,
            val averagePriceItems: Map<ProductId, Price> = emptyMap(),
        ) : Internal

        data class AuthorsResolved(val names: Map<UserId, String>) : Internal
        data class OnlineLoadFailed(val error: Throwable) : Internal
        data class DeviceItemsUpdated(
            val products: List<Product>,
            val recipes: List<Recipe>,
        ) : Internal

        data class FavoritesUpdated(
            val products: List<Product>,
            val recipes: List<Recipe>,
            val copiedProductIds: Set<ProductId> = emptySet(),
            val copiedRecipeIds: Set<RecipeId> = emptySet(),
        ) : Internal

        /** Свои рецепты и то, что записывалось в дневник: для вкладки «Мои». */
        data class MineUpdated(
            val myRecipes: List<Recipe>,
            val diaryRecipeIds: Set<RecipeId>,
            val diaryProductIds: Set<ProductId>,
        ) : Internal

        data class ActionFailed(val error: Throwable) : Internal
    }
}
