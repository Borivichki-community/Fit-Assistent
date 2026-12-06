package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MenuDraft
import dev.andre.nutritionist.domain.model.Recipe
import kotlinx.datetime.LocalDate

sealed interface AiRecipeEvent {
    sealed interface Ui : AiRecipeEvent {
        data class NutritionChanged(val field: AiNutritionField, val value: String) : Ui
        data class PlanPeriodChanged(val period: AiPlanPeriod) : Ui
        data class PlanDateToggled(val date: LocalDate) : Ui
        data class PlanDayRegenerateClicked(val day: Int) : Ui
        data class PlanMealRemoved(val day: Int, val meal: Int) : Ui
        data class PlanDayShown(val day: Int) : Ui
        /** Подобрать одно блюдо в слот дня; [replaceMeal] — номер заменяемого блюда, null — добавить. */
        data class PlanSlotGenerateClicked(val day: Int, val mealType: MealType, val replaceMeal: Int?) : Ui
        data object AddPlanToDiaryClicked : Ui
        /** Окно открыто: пора вернуть незаконченное меню, если оно есть. */
        data object Opened : Ui
        data object NewMenuClicked : Ui
        /** Вернуться к составленному раньше меню. */
        data object SavedMenuClicked : Ui
        data class SlotNoteChanged(val note: String) : Ui
        data class SlotCaloriesChanged(val calories: String) : Ui
        data class SlotPreferenceSelected(val preference: String) : Ui
        data object SlotConfirmed : Ui
        data object SlotDismissed : Ui
        data class QueryChanged(val query: String) : Ui
        data class CaloriesChanged(val calories: Int) : Ui {
            companion object {
                fun fromSlider(value: Float) = CaloriesChanged(value.toInt())
            }
        }
        data class FitRemainingChanged(val enabled: Boolean) : Ui
        data class BudgetChanged(val budgetRub: Int) : Ui
        data class MealTypeSelected(val mealType: MealType) : Ui
        data class DietaryPreferenceSelected(val preference: String) : Ui
        data object GenerateClicked : Ui
        data object RegenerateClicked : Ui
        data object AddRecipeToDiaryClicked : Ui
        data object CancelClicked : Ui
        data object BackClicked : Ui
    }

    sealed interface Internal : AiRecipeEvent {
        data class ProgressUpdated(val phaseText: String, val progress: Float) : Internal
        data class AllowanceLoaded(
            val fitted: dev.andre.nutritionist.domain.model.NutritionFacts?,
            val budgetRub: Int?,
            val note: String? = null,
        ) : Internal
        data class PlanGenerated(val days: List<List<Recipe>>, val templateDays: List<Int> = emptyList()) : Internal
        /** [parts]: отдельные блюда приёма пищи, если их было несколько; [recipe] показывает их вместе. */
        data class RecipeGenerated(
            val recipe: Recipe,
            val isTemplate: Boolean = false,
            val parts: List<Recipe> = emptyList(),
        ) : Internal
        data class RecipeAddedToDiary(val record: MealRecord) : Internal
        data object RecipeAddedToPlan : Internal
        data class GenerationFailed(val error: Throwable) : Internal
        data class DayRegenerated(val day: Int, val meals: List<Recipe>, val isTemplate: Boolean) : Internal
        data class SlotGenerated(val day: Int, val replaceMeal: Int?, val recipe: Recipe) : Internal
        data class DayRegenerationFailed(val error: Throwable) : Internal
        data object PlanAddedToDiary : Internal
        data class DraftLoaded(val draft: MenuDraft) : Internal
        /** [remaining] — блюда по дням, которые добавить не удалось. */
        data class PlanSaveFailed(val remaining: List<List<Recipe>>, val error: Throwable) : Internal
        data class SaveFailed(val error: Throwable) : Internal
    }
}
