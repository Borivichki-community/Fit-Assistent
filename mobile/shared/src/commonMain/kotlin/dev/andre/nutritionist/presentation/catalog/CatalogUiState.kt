package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.CatalogNutritionFilter
import dev.andre.nutritionist.domain.model.CatalogSearchSource

data class CatalogCardUiModel(
    val id: String,
    val kind: CatalogItemKind,
    val title: String,
    val badgeLabel: String,
    val secondaryMetaLabel: String,
    val caloriesLabel: String,
    val caloriesShortLabel: String = caloriesLabel,
    val priceLabel: String?,
    val durationOrBasisLabel: String = secondaryMetaLabel,
    val macrosLabel: String,
    val dailyShareLabel: String,
    val dailySharePercentLabel: String = dailyShareLabel,
    val tags: List<String> = emptyList(),
    val isFavorite: Boolean,
    val photo: PhotoRef? = null,
    /** Автор чужой позиции; для своих и системных позиций пусто. */
    val authorId: UserId? = null,
    val authorLabel: String? = null,
    val warningLabel: String? = null,
)

data class CatalogUiState(
    val mode: CatalogLaunchMode = CatalogLaunchMode.Browse,
    val activeTab: CatalogTab = CatalogTab.ALL_DISHES,
    val query: String = "",
    val filterType: CatalogFilterType = CatalogFilterType.ALL,
    val selectedTypes: Set<CatalogFilterType> = emptySet(),
    val mealFilter: CatalogMealFilter = CatalogMealFilter.ALL,
    val nutritionFilter: CatalogNutritionFilter = CatalogNutritionFilter(),
    val sources: Set<CatalogSearchSource> = emptySet(),
    val filterSheet: CatalogFilterSheet = CatalogFilterSheet.Closed,
    val isPickForDiaryMode: Boolean = false,
    val isPickIngredientMode: Boolean = false,
    val isOnline: Boolean = true,
    val favoriteCount: Int = 0,
    val items: List<CatalogCardUiModel> = emptyList(),
    val content: Content = Content.Loading,
    /** Пояснение, что вместо поиска показано сохранённое на устройстве. */
    val offlineNotice: String? = null,
    /** «Выбрано: 3» в шапке фильтров; null — ничего не выбрано. */
    val filterSummaryLabel: String? = null,
    /** Список пуст при выбранных диетических отметках: у большинства позиций они не заполнены. */
    val isEmptyWithDietTags: Boolean = false,
) {
    sealed interface Content {
        data object Loading : Content
        data object Offline : Content
        data object Empty : Content
        data object Success : Content
        data class Error(val message: String) : Content
    }
}
