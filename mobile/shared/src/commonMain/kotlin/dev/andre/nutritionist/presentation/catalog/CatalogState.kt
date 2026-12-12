package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.model.CatalogNutritionFilter
import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.UserId

enum class CatalogTab {
    ALL_DISHES,
    FAVORITES,

    /** Всё моё на устройстве, как во вкладке «Мои» у упражнений: свои и скопированные, избранное, бывшее в дневнике. */
    MINE,
}

enum class CatalogFilterType {
    ALL,
    RECIPES,
    PRODUCTS,
}

enum class CatalogMealFilter {
    ALL,
    BREAKFAST,
    LUNCH,
    DINNER,
    SNACK,
}

enum class CatalogItemKind {
    PRODUCT,
    RECIPE,
}

sealed interface CatalogLaunchMode {
    data object Browse : CatalogLaunchMode

    data class PickForDiary(
        val mealType: MealType,
        val dateEpochMs: Long,
    ) : CatalogLaunchMode

    /** Выбор блюда для слота плана: карточка откроется с кнопкой «Добавить в план». */
    data class PickForPlan(val mealType: MealType) : CatalogLaunchMode

    data object PickIngredient : CatalogLaunchMode
}

data class CatalogState(
    val mode: CatalogLaunchMode = CatalogLaunchMode.Browse,
    val activeTab: CatalogTab = CatalogTab.ALL_DISHES,
    val query: String = "",
    val filterType: CatalogFilterType = CatalogFilterType.ALL,
    val selectedTypes: Set<CatalogFilterType> = emptySet(),
    val mealFilter: CatalogMealFilter = CatalogMealFilter.ALL,
    val nutritionFilter: CatalogNutritionFilter = CatalogNutritionFilter(),
    val sources: Set<CatalogSearchSource> = emptySet(),
    val filterSheet: CatalogFilterSheet = CatalogFilterSheet.Closed,
    val isOnline: Boolean = true,
    val dailyTargetCalories: Int = 2000,
    val userRegionId: RegionId? = null,
    val currentUserId: UserId? = null,
    val onlineProducts: List<Product> = emptyList(),
    val onlineRecipes: List<Recipe> = emptyList(),
    val averagePrices: Map<ProductId, Money> = emptyMap(),
    val averagePriceItems: Map<ProductId, Price> = emptyMap(),
    val favoriteProducts: List<Product> = emptyList(),
    val favoriteRecipes: List<Recipe> = emptyList(),
    /** Сохранённое на устройстве: показывается вместо поиска, когда связи нет. */
    val deviceProducts: List<Product> = emptyList(),
    val deviceRecipes: List<Recipe> = emptyList(),
    val favoriteProductIds: Set<ProductId> = emptySet(),
    /** Карточки, у которых уже есть копия пользователя. */
    val copiedProductIds: Set<ProductId> = emptySet(),
    val copiedRecipeIds: Set<RecipeId> = emptySet(),
    val favoriteRecipeIds: Set<RecipeId> = emptySet(),
    /** Свои рецепты и копии чужих, сохранённые на устройстве. */
    val myRecipes: List<Recipe> = emptyList(),
    /** Что уже записывалось в дневник: такие карточки попадают во вкладку «Мои». */
    val diaryRecipeIds: Set<RecipeId> = emptySet(),
    val diaryProductIds: Set<ProductId> = emptySet(),
    /** Имена авторов найденных позиций, чтобы показать их в выдаче. */
    val authorNames: Map<UserId, String> = emptyMap(),
    val content: Content = Content.Loading,
) {
    /** Вкладка поиска без связи. */
    val showsDeviceItems: Boolean
        get() = activeTab == CatalogTab.ALL_DISHES && content == Content.Offline

    val offlineProducts: List<Product>
        get() = (favoriteProducts + deviceProducts).distinctBy { it.id }

    val offlineRecipes: List<Recipe>
        get() = (favoriteRecipes + deviceRecipes).distinctBy { it.id }

    /** Вкладка «Избранное» или «Мои»: список собирается на устройстве, без запроса к серверу. */
    val isLocalTab: Boolean
        get() = activeTab != CatalogTab.ALL_DISHES

    val mineProducts: List<Product>
        get() = (
            deviceProducts.filter { (currentUserId != null && it.authorId == currentUserId) || it.id in diaryProductIds } +
                favoriteProducts
            ).distinctBy { it.id }

    val mineRecipes: List<Recipe>
        get() = (
            myRecipes + favoriteRecipes +
                deviceRecipes.filter { (currentUserId != null && it.authorId == currentUserId) || it.id in diaryRecipeIds }
            ).distinctBy { it.id }

    /** Список для вкладки, которая собирается на устройстве; для «Все» — пусто. */
    fun localProducts(tab: CatalogTab = activeTab): List<Product> = when (tab) {
        CatalogTab.ALL_DISHES -> emptyList()
        CatalogTab.FAVORITES -> favoriteProducts
        CatalogTab.MINE -> mineProducts
    }

    fun localRecipes(tab: CatalogTab = activeTab): List<Recipe> = when (tab) {
        CatalogTab.ALL_DISHES -> emptyList()
        CatalogTab.FAVORITES -> favoriteRecipes
        CatalogTab.MINE -> mineRecipes
    }

    sealed interface Content {
        data object Loading : Content
        data object Offline : Content
        data object Empty : Content
        data object Success : Content
        data class Error(val message: String) : Content
    }
}
