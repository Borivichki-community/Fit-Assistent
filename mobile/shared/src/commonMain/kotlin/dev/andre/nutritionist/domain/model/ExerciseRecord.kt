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
    /** Карточка, по которой сделано упражнение; null — записано вручную без карточки. */
    val cardId: ExerciseCardId? = null,
    /** Подходы силового упражнения; по ним следующей тренировке предлагаются веса. */
    val sets: List<ExerciseSet> = emptyList(),
)
