package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import kotlinx.datetime.LocalDate

sealed interface DiaryCommand {
    data class ObserveDate(
        val dateEpochMs: Long,
        val userId: UserId? = null,
    ) : DiaryCommand

    data object ObserveFavorites : DiaryCommand
    data class ObservePlans(val userId: UserId?) : DiaryCommand
    data class SetPlanShown(val planId: MealPlanTemplateId, val isShown: Boolean) : DiaryCommand
    data class DeleteRecord(val id: MealRecordId) : DiaryCommand
    data class ApplyPlan(val plan: MealPlanTemplate, val dates: List<LocalDate>) : DiaryCommand
    data class RemoveApplied(val records: List<MealRecordId>) : DiaryCommand
    data class CopyDayToPlan(val dateEpochMs: Long, val userId: UserId?, val title: String) : DiaryCommand
    data class RestoreRecord(val record: MealRecord) : DiaryCommand
    data class ToggleFavorite(val id: MealRecordId) : DiaryCommand
    data class ScaleRecord(val recordId: MealRecordId, val delta: Double, val portionWeight: Double?) : DiaryCommand
    data class KeepProductCards(val ids: List<String>) : DiaryCommand
    data class KeepRecipeCards(val ids: List<String>) : DiaryCommand
    /** Записи блюд без цены: цена досчитывается по рецепту. */
    data class PriceRecords(val ids: List<MealRecordId>) : DiaryCommand
    data class MoveRecordToMeal(val recordId: MealRecordId, val targetMealType: MealType) : DiaryCommand
    data object SyncPending : DiaryCommand
}
