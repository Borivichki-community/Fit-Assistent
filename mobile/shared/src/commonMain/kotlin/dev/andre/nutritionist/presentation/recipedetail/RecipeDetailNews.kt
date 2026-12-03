package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId

sealed interface RecipeDetailNews {
    data object Leave : RecipeDetailNews
    data class NavigateToIngredient(val productId: ProductId) : RecipeDetailNews
    data object NavigateToPickIngredient : RecipeDetailNews
    data class ShowSnackbar(val message: String) : RecipeDetailNews
    data class ShowUndoRemoveIngredient(val message: String) : RecipeDetailNews
    data class DiaryEntryAdded(val record: MealRecord) : RecipeDetailNews
    data object AddedToPlans : RecipeDetailNews
    data class DiaryEntryUpdated(val record: MealRecord) : RecipeDetailNews
    data class DiaryEntryDeleted(val deletedRecord: MealRecord? = null) : RecipeDetailNews
    data class SavedAndUpdated(val recipeId: RecipeId) : RecipeDetailNews
    data class OpenRecipe(val recipeId: RecipeId) : RecipeDetailNews
}
