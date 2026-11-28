package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.domain.model.MealRecord

sealed interface DiaryNews {
    data class ShowSnackbar(val message: String) : DiaryNews
    data class ShowUndoDeleteRecord(val message: String, val record: MealRecord) : DiaryNews
}
