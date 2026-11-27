package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.calculator.RecipeNutritionCalculator
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.presentation.formatters.MoneyFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter
import kotlin.math.roundToInt

class RecipeDetailUiStateMapper : UiStateMapper<RecipeDetailState, RecipeDetailUiState> {

    override fun map(state: RecipeDetailState): RecipeDetailUiState {
        val draft = RecipeDetailUpdate.buildDraftRecipe(state)
        val totalWeight = draft.totalWeightGrams
        val portionNutrition = RecipeNutritionCalculator.calculatePortion(
            nutritionPer100g = draft.nutrition,
            weightGrams = state.portionGrams,
        )
        val portionCost: Money? = RecipeNutritionCalculator.calculatePortionCost(
            totalCost = draft.estimatedCost,
            totalWeightGrams = totalWeight,
            portionWeightGrams = state.portionGrams,
        )
        val shareRatio = if (state.dailyTargetCalories > 0) {
            portionNutrition.calories / state.dailyTargetCalories.toDouble()
        } else {
            0.0
        }

        val ingredientUiModels = draft.ingredients.map { ing ->
            val factor = ing.weightGrams / 100.0
            val kcal = (ing.nutritionPer100g.calories * factor).roundToInt()
            val cost = ing.cost?.takeIf { it.amountMinor > 0L }?.let { MoneyFormatter.format(it) }
            RecipeIngredientUiModel(
                id = ing.id,
                name = ing.name,
                weightGrams = ing.weightGrams,
                weightLabel = NutritionFormatter.formatGram(ing.weightGrams),
                nutritionSummaryLabel = "$kcal ккал • Б ${NutritionFormatter.formatMacroValue(ing.nutritionPer100g.proteins * factor)}г",
                costLabel = cost,
            )
        }

        val uiContent = when (val c = state.content) {
            RecipeDetailState.Content.Loading -> RecipeDetailUiState.Content.Loading
            is RecipeDetailState.Content.Ready -> RecipeDetailUiState.Content.Ready(
                isSaving = c.isSaving,
                isPublishing = c.isPublishing,
                isLoggingToDiary = c.isLoggingToDiary,
            )
            is RecipeDetailState.Content.Error -> RecipeDetailUiState.Content.Error(c.message)
        }

        val headerTitle = when {
            state.recipeId == null && state.mealRecordId == null -> "Новый рецепт"
            state.title.isNotBlank() -> state.title
            else -> "Рецепт"
        }

        return RecipeDetailUiState(
            title = state.title,
            headerTitle = headerTitle,
            isCreateMode = state.recipeId == null && state.mealRecordId == null,
            isEditable = state.isEditable,
            isOwnedByCurrentUser = state.isOwnedByCurrentUser,
            isPublic = state.visibility == ContentVisibility.PUBLIC,
            isFavorite = state.isFavorite,
            isDiaryEditMode = state.mealRecordId != null,
            description = state.description,
            instructions = state.instructions,
            selectedMealType = state.targetMealType,
            cookingTimeMinutes = state.cookingTimeMinutes,
            cookingTimeLabel = if (state.cookingTimeMinutes > 0) "${state.cookingTimeMinutes} мин" else "Не указано",
            servingsCount = state.servingsCount,
            servingsLabel = formatServingsLabel(state.servingsCount),
            totalWeightLabel = NutritionFormatter.formatGram(totalWeight),
            totalCostLabel = draft.estimatedCost.takeIf { it.amountMinor > 0L }?.let { MoneyFormatter.format(it) },
            portionGrams = state.portionGrams,
            portionWeightLabel = NutritionFormatter.formatGram(state.portionGrams),
            portionCaloriesLabel = NutritionFormatter.formatCalories(portionNutrition.calories),
            portionProteinsLabel = NutritionFormatter.formatGram(portionNutrition.proteins),
            portionFatsLabel = NutritionFormatter.formatGram(portionNutrition.fats),
            portionCarbsLabel = NutritionFormatter.formatGram(portionNutrition.carbs),
            portionCostLabel = portionCost?.let { MoneyFormatter.format(it) },
            dailyShareLabel = "${NutritionFormatter.formatPercentage(shareRatio)} от суточной нормы",
            manualNutritionOverride = state.manualNutritionOverride,
            caloriesPer100gInput = state.caloriesPer100gInput,
            proteinsPer100gInput = state.proteinsPer100gInput,
            fatsPer100gInput = state.fatsPer100gInput,
            carbsPer100gInput = state.carbsPer100gInput,
            per100gSummaryLabel = "${draft.nutrition.calories.roundToInt()} ккал / 100 г",
            ingredients = ingredientUiModels,
            content = uiContent,
        )
    }

    private fun formatServingsLabel(count: Int): String = when {
        count % 10 == 1 && count % 100 != 11 -> "$count порция"
        count % 10 in 2..4 && count % 100 !in 12..14 -> "$count порции"
        else -> "$count порций"
    }
}
