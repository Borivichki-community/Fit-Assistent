package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.presentation.addmeal.NewCardKind
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import dev.andre.nutritionist.presentation.catalog.CatalogTab

sealed interface MealPlansNews {
    data class ShowSnackbar(val message: String) : MealPlansNews
    data class ShowUndoRemove(val message: String, val actionLabel: String) : MealPlansNews
    data class NavigateToCatalog(val placement: MealPlanPlacement, val tab: CatalogTab) : MealPlansNews
    /** Каталог упражнений: выбранное упражнение встаёт в раздел «Тренировка» этого дня плана. */
    data class NavigateToExercises(val placement: MealPlanPlacement) : MealPlansNews
    data class NavigateToCreate(val placement: MealPlanPlacement, val kind: NewCardKind) : MealPlansNews
    data class NavigateToAiGenerator(val placement: MealPlanPlacement, val targetCalories: Int) : MealPlansNews
    data class NavigateToPlanGenerator(
        val planId: dev.andre.nutritionist.domain.model.MealPlanTemplateId,
        val dayNumber: Int,
        val durationDays: Int,
        val targetCalories: Int,
    ) : MealPlansNews
}
