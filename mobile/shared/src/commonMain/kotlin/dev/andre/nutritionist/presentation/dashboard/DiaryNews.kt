package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId

sealed interface DiaryNews {
    data class ShowSnackbar(val message: String) : DiaryNews
    data class ShowUndoDeleteRecord(val message: String, val record: MealRecord) : DiaryNews
    data class ShowUndoPlan(val message: String, val records: List<MealRecordId>) : DiaryNews
}
