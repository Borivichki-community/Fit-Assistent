package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId

sealed interface RecipeDetailCommand {
    data class Load(
        val recipeId: RecipeId?,
        val mealRecordId: dev.andre.nutritionist.domain.model.MealRecordId?,
        val isEditable: Boolean = false,
    ) : RecipeDetailCommand

    data class ResolveIngredientPrice(val productId: ProductId) : RecipeDetailCommand
    data class ToggleFavorite(val recipe: Recipe) : RecipeDetailCommand
    data class ForkToMine(val originId: RecipeId, val newTitle: String?) : RecipeDetailCommand

    data class Save(
        val isCreateMode: Boolean,
        val isOwnedByUser: Boolean,
        val recipe: Recipe,
        val portionGrams: Double,
        val mealType: MealType,
        val originalMealRecord: MealRecord?,
        val isFavorite: Boolean,
    ) : RecipeDetailCommand

    data class Publish(
        val isOwnedByUser: Boolean,
        val recipe: Recipe,
        val isFavorite: Boolean,
    ) : RecipeDetailCommand

    data class AddToDiary(
        val recipe: Recipe,
        val portionGrams: Double,
        val mealType: MealType,
        val dateEpochMs: Long,
    ) : RecipeDetailCommand

    data class DeleteFromDiary(val mealRecordId: dev.andre.nutritionist.domain.model.MealRecordId) : RecipeDetailCommand
}
