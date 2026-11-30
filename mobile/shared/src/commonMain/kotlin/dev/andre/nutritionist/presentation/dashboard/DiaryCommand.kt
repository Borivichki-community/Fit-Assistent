package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.UserId

sealed interface DiaryCommand {
    data class ObserveDate(
        val dateEpochMs: Long,
        val userId: UserId? = null,
    ) : DiaryCommand

    data object ObserveFavorites : DiaryCommand
    data class ObserveActivePlan(val userId: UserId?) : DiaryCommand
    data object DismissActivePlan : DiaryCommand
    data class DeleteRecord(val id: MealRecordId) : DiaryCommand
    data class RestoreRecord(val record: MealRecord) : DiaryCommand
    data class ToggleFavorite(val id: MealRecordId) : DiaryCommand
    data class ScaleRecord(val recordId: MealRecordId, val delta: Double, val portionWeight: Double?) : DiaryCommand
    data class MoveRecordToMeal(val recordId: MealRecordId, val targetMealType: MealType) : DiaryCommand
    data object SyncPending : DiaryCommand
}
