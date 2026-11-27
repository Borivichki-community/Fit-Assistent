package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.presentation.formatters.MoneyFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter

class CatalogUiStateMapper : UiStateMapper<CatalogState, CatalogUiState> {

    override fun map(state: CatalogState): CatalogUiState {
        val rawProducts = when (state.activeTab) {
            CatalogTab.ALL_DISHES -> state.onlineProducts
            CatalogTab.FAVORITES -> state.favoriteProducts
        }
        val rawRecipes = when (state.activeTab) {
            CatalogTab.ALL_DISHES -> state.onlineRecipes
            CatalogTab.FAVORITES -> state.favoriteRecipes
        }
        val localQuery = if (state.activeTab == CatalogTab.FAVORITES) state.query else ""

        val filtered = filterCatalogItems(
            products = rawProducts,
            recipes = rawRecipes,
            query = localQuery,
            filterType = state.filterType,
            mealFilter = state.mealFilter,
        )

        val cards =
            filtered.recipes.map { it.toCardUiModel(state) } +
                filtered.products.map { it.toCardUiModel(state) }

        val uiContent = when (val c = state.content) {
            CatalogState.Content.Loading -> CatalogUiState.Content.Loading
            CatalogState.Content.Offline -> CatalogUiState.Content.Offline
            CatalogState.Content.Empty -> CatalogUiState.Content.Empty
            is CatalogState.Content.Success -> CatalogUiState.Content.Success(isSubmitting = c.isSubmitting)
            is CatalogState.Content.Error -> CatalogUiState.Content.Error(c.message)
        }

        return CatalogUiState(
            mode = state.mode,
            activeTab = state.activeTab,
            query = state.query,
            filterType = state.filterType,
            mealFilter = state.mealFilter,
            isPickForDiaryMode = state.mode is CatalogLaunchMode.PickForDiary,
            isPickIngredientMode = state.mode is CatalogLaunchMode.PickIngredient,
            isOnline = state.isOnline,
            items = cards,
            content = uiContent,
        )
    }

    private fun Recipe.toCardUiModel(state: CatalogState): CatalogCardUiModel {
        val caloriesPer100g = nutrition.calories
        val shareRatio = if (state.dailyTargetCalories > 0) {
            caloriesPer100g / state.dailyTargetCalories.toDouble()
        } else {
            0.0
        }
        val badge = when {
            cookingTimeMinutes > 0 -> "Готово за $cookingTimeMinutes мин"
            else -> "Рецепт"
        }
        val priceLabel = estimatedCost.takeIf { it.amountMinor > 0L }?.let { MoneyFormatter.format(it) }
        val p = NutritionFormatter.formatMacroValue(nutrition.proteins)
        val f = NutritionFormatter.formatMacroValue(nutrition.fats)
        val cb = NutritionFormatter.formatMacroValue(nutrition.carbs)
        return CatalogCardUiModel(
            id = id.raw,
            kind = CatalogItemKind.RECIPE,
            title = title,
            badgeLabel = badge,
            secondaryMetaLabel = mealType.toRussianTitle(),
            caloriesLabel = "${caloriesPer100g.toInt()} ккал / 100г",
            priceLabel = priceLabel,
            macrosLabel = "Б: ${p}г • Ж: ${f}г • У: ${cb}г",
            dailyShareLabel = "${NutritionFormatter.formatPercentage(shareRatio)} от суточной нормы",
            isFavorite = id in state.favoriteRecipeIds,
        )
    }

    private fun Product.toCardUiModel(state: CatalogState): CatalogCardUiModel {
        val caloriesPer100g = nutritionPer100g.calories
        val shareRatio = if (state.dailyTargetCalories > 0) {
            caloriesPer100g / state.dailyTargetCalories.toDouble()
        } else {
            0.0
        }
        val price: Money? = state.averagePrices[id] ?: prices.firstOrNull()?.price?.amount
        val priceLabel = price?.takeIf { it.amountMinor > 0L }?.let { MoneyFormatter.format(it) }
        val p = NutritionFormatter.formatMacroValue(nutritionPer100g.proteins)
        val f = NutritionFormatter.formatMacroValue(nutritionPer100g.fats)
        val cb = NutritionFormatter.formatMacroValue(nutritionPer100g.carbs)
        return CatalogCardUiModel(
            id = id.raw,
            kind = CatalogItemKind.PRODUCT,
            title = name,
            badgeLabel = category.ifBlank { "Продукт" },
            secondaryMetaLabel = "на 100 г",
            caloriesLabel = "${caloriesPer100g.toInt()} ккал / 100г",
            priceLabel = priceLabel,
            macrosLabel = "Б: ${p}г • Ж: ${f}г • У: ${cb}г",
            dailyShareLabel = "${NutritionFormatter.formatPercentage(shareRatio)} от суточной нормы",
            isFavorite = id in state.favoriteProductIds,
        )
    }

    private fun MealType.toRussianTitle(): String = when (this) {
        MealType.BREAKFAST -> "Завтрак"
        MealType.LUNCH -> "Обед"
        MealType.DINNER -> "Ужин"
        MealType.SNACK -> "Перекус"
    }

    companion object {
        data class FilteredItems(
            val products: List<Product>,
            val recipes: List<Recipe>,
        ) {
            val hasAny: Boolean get() = products.isNotEmpty() || recipes.isNotEmpty()
        }

        fun filterCatalogItems(
            products: List<Product>,
            recipes: List<Recipe>,
            query: String,
            filterType: CatalogFilterType,
            mealFilter: CatalogMealFilter,
        ): FilteredItems {
            val trimmed = query.trim()
            val includeProducts = filterType != CatalogFilterType.RECIPES && mealFilter == CatalogMealFilter.ALL
            val includeRecipes = filterType != CatalogFilterType.PRODUCTS

            val filteredProducts = if (includeProducts) {
                products.filter { product ->
                    trimmed.isEmpty() ||
                        product.name.contains(trimmed, ignoreCase = true) ||
                        product.category.contains(trimmed, ignoreCase = true)
                }
            } else {
                emptyList()
            }

            val filteredRecipes = if (includeRecipes) {
                recipes.filter { recipe ->
                    val matchesQuery = trimmed.isEmpty() || recipe.title.contains(trimmed, ignoreCase = true)
                    val matchesMeal = when (mealFilter) {
                        CatalogMealFilter.ALL -> true
                        CatalogMealFilter.BREAKFAST -> recipe.mealType == MealType.BREAKFAST
                        CatalogMealFilter.LUNCH -> recipe.mealType == MealType.LUNCH
                        CatalogMealFilter.DINNER -> recipe.mealType == MealType.DINNER
                        CatalogMealFilter.SNACK -> recipe.mealType == MealType.SNACK
                    }
                    matchesQuery && matchesMeal
                }
            } else {
                emptyList()
            }

            return FilteredItems(products = filteredProducts, recipes = filteredRecipes)
        }
    }
}
