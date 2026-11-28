package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.Recipe

sealed interface CatalogCommand {
    data object ObserveConnectivity : CatalogCommand
    data object ObserveFavorites : CatalogCommand
    data object LoadDailyTarget : CatalogCommand
    data class SearchOnline(
        val query: String,
        val filterType: CatalogFilterType,
        val forceRefresh: Boolean = false,
    ) : CatalogCommand

    data class ToggleFavoriteProduct(val product: Product) : CatalogCommand
    data class ToggleFavoriteRecipe(val recipe: Recipe) : CatalogCommand
    data class AddProductToDiary(
        val product: Product,
        val mealType: MealType,
        val dateEpochMs: Long,
    ) : CatalogCommand

    data class AddRecipeToDiary(
        val recipe: Recipe,
        val mealType: MealType,
        val dateEpochMs: Long,
    ) : CatalogCommand
}
