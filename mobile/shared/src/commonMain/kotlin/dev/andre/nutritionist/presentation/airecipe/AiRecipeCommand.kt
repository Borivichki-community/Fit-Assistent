package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement

sealed interface AiRecipeCommand {
    data class Generate(val prompt: AiRecipePrompt, val excludedTitles: List<String> = emptyList()) : AiRecipeCommand
    data class AddRecipeToDiary(val recipe: Recipe, val mealType: MealType, val dateEpochMs: Long) : AiRecipeCommand
    data class AddRecipeToPlan(val recipe: Recipe, val placement: MealPlanPlacement) : AiRecipeCommand
    data object Cancel : AiRecipeCommand
}
