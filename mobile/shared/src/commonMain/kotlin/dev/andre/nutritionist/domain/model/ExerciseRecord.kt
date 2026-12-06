package dev.andre.nutritionist.domain.model

import kotlinx.datetime.LocalDate

/** Откуда взята запись об упражнении. */
enum class ExerciseSource { MANUAL }

/** Упражнение или тренировка за день: что делал, сколько минут и сколько калорий потратил. */
data class ExerciseRecord(
    val id: ExerciseRecordId,
    val day: LocalDate,
    val name: String,
    val minutes: Int,
    val caloriesBurned: Int,
    val source: ExerciseSource = ExerciseSource.MANUAL,
)
