package dev.andre.nutritionist.domain.activity

import kotlinx.datetime.LocalDate

/** Что мешает читать данные Health Connect (его читают и Google Fit, и Samsung Health). */
enum class HealthAvailability {
    /** Телефон не поддерживает Health Connect. */
    NOT_SUPPORTED,

    /** Приложение Health Connect нужно установить или обновить. */
    NEEDS_INSTALL,

    /** Человек ещё не разрешил читать шаги, калории и тренировки. */
    NEEDS_PERMISSION,

    READY,
}

data class HealthWorkout(val title: String, val minutes: Int, val caloriesBurned: Int)

/** Шаги, активные калории и тренировки за один день. */
data class DayActivity(
    val steps: Long,
    val activeCalories: Int,
    val workouts: List<HealthWorkout>,
)

/** Чтение активности из Health Connect; на других платформах реализации нет. */
interface HealthActivityGateway {
    suspend fun availability(): HealthAvailability

    suspend fun readDay(day: LocalDate): Result<DayActivity>
}
