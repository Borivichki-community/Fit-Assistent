package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.domain.model.DailyNutritionBalance
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId

sealed interface DiaryEvent {

    sealed interface Ui : DiaryEvent {
        data class DateSelected(
            val dateEpochMs: Long,
            val userId: UserId? = null,
        ) : Ui

        data object PreviousWeekClicked : Ui
        data object NextWeekClicked : Ui
        data object Retry : Ui
        data class ToggleMealSection(val mealType: MealType) : Ui
        data class DeleteRecord(val id: MealRecordId) : Ui
        data object UndoDeleteRecord : Ui
        data object PlanPickerOpened : Ui
        data object PlanPickerClosed : Ui
        data class PlanShown(val planId: MealPlanTemplateId) : Ui
        data class PlanHidden(val planId: MealPlanTemplateId) : Ui
        data class ShowExternalDeletedRecord(val record: MealRecord) : Ui
        data class ToggleFavorite(val id: MealRecordId) : Ui
        data class ScaleRecord(val recordId: MealRecordId, val delta: Double) : Ui
        data class MoveRecordToMeal(val recordId: MealRecordId, val targetMealType: MealType) : Ui
        data object ManualSyncClicked : Ui
    }

    sealed interface Internal : DiaryEvent {
        data class PlansLoaded(val shown: List<MealPlanTemplate>, val hidden: List<MealPlanTemplate>) : Internal

        data class RecordsLoaded(
            val records: List<MealRecord>,
            val balance: DailyNutritionBalance,
            val totalCost: Money = Money.ZERO,
            val weeklyBudget: Double = 0.0,
            val targetCalories: Int = balance.targetCalories,
            val loggedDatesInWeek: Set<LocalDate> = emptySet(),
            val showCompleteProfileBanner: Boolean = false,
            val recipePortionWeights: Map<RecipeId, Double> = emptyMap(),
        ) : Internal

        data class FavoritesUpdated(
            val productIds: Set<dev.andre.nutritionist.domain.model.ProductId>,
            val recipeIds: Set<dev.andre.nutritionist.domain.model.RecipeId>,
        ) : Internal

        data class FavoriteToggled(val isFavorite: Boolean) : Internal
        data class RecordMoved(val targetMealType: MealType) : Internal
        data class RecordDeleted(val record: MealRecord) : Internal
        data object RecordRestored : Internal
        data class SyncFinished(val syncedCount: Int) : Internal
        data class Failed(val error: Throwable) : Internal
    }
}
