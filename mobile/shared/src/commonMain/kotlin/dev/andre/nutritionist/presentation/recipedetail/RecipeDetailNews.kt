package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.RecipeId

sealed interface RecipeDetailNews {
    data object NavigateToPickIngredient : RecipeDetailNews
    data class ShowSnackbar(val message: String) : RecipeDetailNews
    data class DiaryEntryAdded(val record: MealRecord) : RecipeDetailNews
    data class DiaryEntryUpdated(val record: MealRecord) : RecipeDetailNews
    data object DiaryEntryDeleted : RecipeDetailNews
    data class SavedAndUpdated(val recipeId: RecipeId) : RecipeDetailNews
}
