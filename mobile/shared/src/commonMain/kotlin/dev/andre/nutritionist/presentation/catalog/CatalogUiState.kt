package dev.andre.nutritionist.presentation.catalog

data class CatalogCardUiModel(
    val id: String,
    val kind: CatalogItemKind,
    val title: String,
    val badgeLabel: String,
    val secondaryMetaLabel: String,
    val caloriesLabel: String,
    val priceLabel: String?,
    val macrosLabel: String,
    val dailyShareLabel: String,
    val isFavorite: Boolean,
)

data class CatalogUiState(
    val mode: CatalogLaunchMode = CatalogLaunchMode.Browse,
    val activeTab: CatalogTab = CatalogTab.ALL_DISHES,
    val query: String = "",
    val filterType: CatalogFilterType = CatalogFilterType.ALL,
    val mealFilter: CatalogMealFilter = CatalogMealFilter.ALL,
    val isPickForDiaryMode: Boolean = false,
    val isPickIngredientMode: Boolean = false,
    val isOnline: Boolean = true,
    val items: List<CatalogCardUiModel> = emptyList(),
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data object Offline : Content
        data object Empty : Content
        data class Success(val isSubmitting: Boolean = false) : Content
        data class Error(val message: String) : Content
    }
}
