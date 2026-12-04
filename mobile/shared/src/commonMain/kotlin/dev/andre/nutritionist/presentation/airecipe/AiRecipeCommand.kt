package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.MenuDraft
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import kotlinx.datetime.LocalDate

sealed interface AiRecipeCommand {
    data class Generate(val prompt: AiRecipePrompt, val excludedTitles: List<String> = emptyList()) : AiRecipeCommand
    data class AddRecipeToDiary(val recipe: Recipe, val mealType: MealType, val dateEpochMs: Long) : AiRecipeCommand
    data class AddRecipeToPlan(val recipe: Recipe, val placement: MealPlanPlacement) : AiRecipeCommand
    data class RegenerateDay(val prompt: AiRecipePrompt, val day: Int, val excludedTitles: List<String>) : AiRecipeCommand
    data class GenerateSlot(
        val prompt: AiRecipePrompt,
        val day: Int,
        val mealType: MealType,
        val replaceMeal: Int?,
        val excludedTitles: List<String>,
        /** Чего хочется вместо прежнего блюда. */
        val note: String = "",
        val calories: Int,
        val preference: String = "",
    ) : AiRecipeCommand
    data class AddPlanToDiary(val days: List<PlannedDay>) : AiRecipeCommand
    /** [dayNumbers] — номер дня плана для каждого элемента [days]. */
    data class AddMenuToPlan(
        val days: List<PlannedDay>,
        val dayNumbers: List<Int>,
        val planId: dev.andre.nutritionist.domain.model.MealPlanTemplateId,
    ) : AiRecipeCommand
    data object Cancel : AiRecipeCommand
    data object LoadDraft : AiRecipeCommand
    /** null — меню опустело, черновик больше не нужен. */
    data class SaveDraft(val draft: MenuDraft?) : AiRecipeCommand
}

data class PlannedDay(val date: LocalDate, val meals: List<Recipe>)
