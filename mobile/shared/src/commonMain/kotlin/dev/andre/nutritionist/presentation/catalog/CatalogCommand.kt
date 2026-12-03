package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.CatalogNutritionFilter
import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.Recipe

sealed interface CatalogCommand {
    data object ObserveConnectivity : CatalogCommand
    data object ObserveFavorites : CatalogCommand
    data object LoadDailyTarget : CatalogCommand
    data class RecordSearchQuery(val query: String) : CatalogCommand
    data class ResolveAuthors(val authorIds: Set<UserId>) : CatalogCommand
    data class SearchOnline(
        val query: String,
        val filterType: CatalogFilterType,
        val forceRefresh: Boolean = false,
        val nutrition: CatalogNutritionFilter = CatalogNutritionFilter(),
        val sources: Set<CatalogSearchSource> = emptySet(),
    ) : CatalogCommand

    data class ToggleFavoriteProduct(val product: Product) : CatalogCommand
    data class ToggleFavoriteRecipe(val recipe: Recipe) : CatalogCommand
}
