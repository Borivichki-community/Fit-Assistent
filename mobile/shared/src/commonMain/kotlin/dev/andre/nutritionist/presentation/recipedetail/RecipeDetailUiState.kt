package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.RecipeIngredientId

data class RecipeIngredientUiModel(
    val id: RecipeIngredientId,
    val name: String,
    val weightGrams: Double,
    val weightLabel: String,
    val nutritionSummaryLabel: String,
    val costLabel: String?,
)

data class RecipeDetailUiState(
    val title: String = "",
    val headerTitle: String = "",
    val isCreateMode: Boolean = false,
    val isEditable: Boolean = false,
    val isOwnedByCurrentUser: Boolean = false,
    val isPublic: Boolean = false,
    val isFavorite: Boolean = false,
    val isDiaryEditMode: Boolean = false,
    val description: String = "",
    val instructions: String = "",
    val selectedMealType: MealType = MealType.LUNCH,
    val cookingTimeMinutes: Int = 0,
    val cookingTimeLabel: String = "0 мин",
    val servingsCount: Int = 1,
    val servingsLabel: String = "1 порция",
    val totalWeightLabel: String = "0 г",
    val totalCostLabel: String? = null,
    val portionGrams: Double = 100.0,
    val portionWeightLabel: String = "100 г",
    val portionCaloriesLabel: String = "0 ккал",
    val portionProteinsLabel: String = "0 г",
    val portionFatsLabel: String = "0 г",
    val portionCarbsLabel: String = "0 г",
    val portionCostLabel: String? = null,
    val dailyShareLabel: String = "0% от суточной нормы",
    val manualNutritionOverride: Boolean = false,
    val caloriesPer100gInput: String = "",
    val proteinsPer100gInput: String = "",
    val fatsPer100gInput: String = "",
    val carbsPer100gInput: String = "",
    val per100gSummaryLabel: String = "0 ккал / 100 г",
    val ingredients: List<RecipeIngredientUiModel> = emptyList(),
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data class Ready(
            val isSaving: Boolean = false,
            val isPublishing: Boolean = false,
            val isLoggingToDiary: Boolean = false,
        ) : Content

        data class Error(val message: String) : Content
    }
}
