package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.UserId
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
import dev.andre.nutritionist.presentation.formatters.PopularityFormatter
import dev.andre.nutritionist.presentation.formatters.TagFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionWarningFormatter

class CatalogUiStateMapper : UiStateMapper<CatalogState, CatalogUiState> {

    override fun map(state: CatalogState): CatalogUiState {
        val isLocal = state.isLocalTab || state.showsDeviceItems
        val rawProducts = when {
            state.showsDeviceItems -> state.offlineProducts
            state.isLocalTab -> state.localProducts()
            else -> state.onlineProducts
        }
        val rawRecipes = when {
            state.showsDeviceItems -> state.offlineRecipes
            state.isLocalTab -> state.localRecipes()
            else -> state.onlineRecipes
        }
        // Поиск по сохранённому идёт на устройстве, найденное сервером уже отобрано им.
        val localQuery = if (isLocal) state.query else ""

        val filtered = filterCatalogItems(
            products = rawProducts,
            recipes = rawRecipes,
            query = localQuery,
            filterType = state.filterType,
            mealFilter = state.mealFilter,
        )

        val recipes = filtered.recipes.filter {
            state.nutritionFilter.matches(it.nutrition) &&
                state.nutritionFilter.matchesTags(it.tags) &&
                (!isLocal || it.matchesCatalogSources(state.sources, state.currentUserId))
        }
        val products = filtered.products.filter {
            state.nutritionFilter.matches(it.nutritionPer100g) &&
                state.nutritionFilter.matchesTags(it.tags) &&
                (!isLocal || it.matchesCatalogSources(state.sources, state.currentUserId))
        }
        val (systemRecipes, otherRecipes) = recipes.partition { it.authorType == dev.andre.nutritionist.domain.model.RecipeAuthorType.SYSTEM }
        val (systemProducts, otherProducts) = products.partition { it.authorId == null }
        val cards = systemRecipes.map { it.toCardUiModel(state) } +
            systemProducts.map { it.toCardUiModel(state) } +
            otherRecipes.map { it.toCardUiModel(state) } +
            otherProducts.map { it.toCardUiModel(state) }

        val uiContent = when (val c = state.content) {
            CatalogState.Content.Loading -> CatalogUiState.Content.Loading
            CatalogState.Content.Offline ->
                if (cards.isEmpty()) CatalogUiState.Content.Offline else CatalogUiState.Content.Success
            CatalogState.Content.Empty -> CatalogUiState.Content.Empty
            CatalogState.Content.Success -> if (cards.isEmpty()) CatalogUiState.Content.Empty else CatalogUiState.Content.Success
            is CatalogState.Content.Error -> CatalogUiState.Content.Error(c.message)
        }

        return CatalogUiState(
            mode = state.mode,
            activeTab = state.activeTab,
            query = state.query,
            filterType = state.filterType,
            mealFilter = state.mealFilter,
            nutritionFilter = state.nutritionFilter,
            sources = state.sources,
            selectedTypes = state.selectedTypes,
            filterSheet = state.filterSheet,
            isPickForDiaryMode = state.mode is CatalogLaunchMode.PickForDiary ||
                state.mode is CatalogLaunchMode.PickForPlan,
            isPickIngredientMode = state.mode is CatalogLaunchMode.PickIngredient,
            isOnline = state.isOnline,
            favoriteCount = state.favoriteProductIds.size + state.favoriteRecipeIds.size,
            items = cards,
            content = uiContent,
            offlineNotice = "Нет сети: показано сохранённое на устройстве".takeIf {
                state.showsDeviceItems && cards.isNotEmpty()
            },
            isEmptyWithDietTags = uiContent == CatalogUiState.Content.Empty && state.nutritionFilter.tags.isNotEmpty(),
            filterSummaryLabel = filterSummary(state),
        )
    }

    /** Сколько условий выбрано в открытых фильтрах: вид, источники, отметки и заполненные границы КБЖУ. */
    private fun filterSummary(state: CatalogState): String? {
        val editing = state.filterSheet as? CatalogFilterSheet.Editing ?: return null
        val types = if (state.mode == CatalogLaunchMode.PickIngredient) 0 else state.selectedTypes.size
        val count = types + state.sources.size + editing.tags.size +
            editing.values.values.count { it.isNotBlank() }
        return if (count > 0) "Выбрано: $count" else null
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
            tags = listOfNotNull("Есть ваша версия".takeIf { id in state.copiedRecipeIds }) +
                PopularityFormatter.labels(visibility, likesCount, copiesCount) +
                TagFormatter.labels(tags, nutrition, cookingTimeMinutes, extraTags),
            photo = imageId?.let { PhotoRef(PhotoKind.RECIPE, it) },
            isFavorite = id in state.favoriteRecipeIds,
            authorId = foreignAuthor(authorId.takeIf { authorType != RecipeAuthorType.SYSTEM }, state),
            authorLabel = authorLabel(authorId.takeIf { authorType != RecipeAuthorType.SYSTEM }, state),
            warningLabel = NutritionWarningFormatter.short(nutrition),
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
            tags = listOfNotNull("Есть ваша версия".takeIf { id in state.copiedProductIds }) +
                PopularityFormatter.labels(visibility, likesCount, copiesCount) +
                TagFormatter.labels(tags, nutritionPer100g, extra = extraTags),
            photo = imageId?.let { PhotoRef(PhotoKind.PRODUCT, it) },
            isFavorite = id in state.favoriteProductIds,
            authorId = foreignAuthor(authorId, state),
            authorLabel = authorLabel(authorId, state),
            warningLabel = NutritionWarningFormatter.short(nutritionPer100g, category),
        )
    }

    private fun foreignAuthor(authorId: UserId?, state: CatalogState): UserId? =
        authorId?.takeIf { it.raw.isNotBlank() && it != state.currentUserId && it in state.authorNames }

    private fun authorLabel(authorId: UserId?, state: CatalogState): String? =
        foreignAuthor(authorId, state)?.let { "Автор: ${state.authorNames.getValue(it)}" }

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
