package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.calculator.ProductPriceCalculator
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Price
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
            favoriteCount = state.favoriteProductIds.size + state.favoriteRecipeIds.size,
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
        val durationLabel = if (cookingTimeMinutes > 0) "$cookingTimeMinutes мин" else "на 100 г"
        val priceLabel = estimatedCost.takeIf { it.amountMinor > 0L }?.let { MoneyFormatter.format(it) }
        val p = NutritionFormatter.formatMacroValue(nutrition.proteins)
        val f = NutritionFormatter.formatMacroValue(nutrition.fats)
        val cb = NutritionFormatter.formatMacroValue(nutrition.carbs)
        val shareText = "${NutritionFormatter.formatPercentage(shareRatio)} от суточной нормы"
        val recipeTags = buildList {
            if (nutrition.proteins >= 15.0) add("#ПП")
            if (nutrition.carbs <= 10.0) add("#Низкоуглеводное")
        }
        return CatalogCardUiModel(
            id = id.raw,
            kind = CatalogItemKind.RECIPE,
            title = title,
            badgeLabel = badge,
            secondaryMetaLabel = mealType.toRussianTitle(),
            caloriesLabel = "${caloriesPer100g.toInt()} ккал / 100г",
            caloriesShortLabel = "${caloriesPer100g.toInt()} ккал",
            priceLabel = priceLabel,
            durationOrBasisLabel = durationLabel,
            macrosLabel = "Б: ${p}г • Ж: ${f}г • У: ${cb}г",
            dailyShareLabel = shareText,
            dailySharePercentLabel = shareText,
            tags = recipeTags,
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
        val price: Price? = state.averagePriceItems[id]
            ?: prices.firstOrNull()?.price
            ?: state.averagePrices[id]?.let { Price(amount = it, unit = "KG") }
        val normalizedCost = price?.let { ProductPriceCalculator.per100gCost(it) }
        val priceLabel = normalizedCost?.takeIf { it.amountMinor > 0L }?.let { MoneyFormatter.format(it) }
        val basisLabel = when (price?.unit?.trim()?.uppercase()) {
            "UNIT", "PIECE", "ШТ" -> "за 1 шт"
            else -> "на 100 г"
        }
        val p = NutritionFormatter.formatMacroValue(nutritionPer100g.proteins)
        val f = NutritionFormatter.formatMacroValue(nutritionPer100g.fats)
        val cb = NutritionFormatter.formatMacroValue(nutritionPer100g.carbs)
        val shareText = "${NutritionFormatter.formatPercentage(shareRatio)} от суточной нормы"
        val catLabel = category.ifBlank { "Продукт" }
        val productTags = buildList {
            add("#Продукт")
            if (nutritionPer100g.proteins >= 15.0) add("#Высокий белок")
        }
        return CatalogCardUiModel(
            id = id.raw,
            kind = CatalogItemKind.PRODUCT,
            title = name,
            badgeLabel = catLabel,
            secondaryMetaLabel = basisLabel,
            caloriesLabel = "${caloriesPer100g.toInt()} ккал / 100г",
            caloriesShortLabel = "${caloriesPer100g.toInt()} ккал",
            priceLabel = priceLabel,
            durationOrBasisLabel = basisLabel,
            macrosLabel = "Б: ${p}г • Ж: ${f}г • У: ${cb}г",
            dailyShareLabel = shareText,
            dailySharePercentLabel = shareText,
            tags = productTags,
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
