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

    /** Health Connect нет, но шаги можно считать датчиком телефона: нужно разрешение на физическую активность. */
    NEEDS_SENSOR_PERMISSION,

    READY,
}

data class HealthWorkout(val title: String, val minutes: Int, val caloriesBurned: Int)

/** Шаги, активные калории и тренировки за один день. */
data class DayActivity(
    val steps: Long,
    val activeCalories: Int,
    val workouts: List<HealthWorkout>,
    val source: ActivitySource = ActivitySource.HEALTH_CONNECT,
)

/** Откуда шаги: из Health Connect (туда пишут шагомеры, часы, Samsung Health) или с датчика самого телефона. */
enum class ActivitySource { HEALTH_CONNECT, PHONE_SENSOR }

/** Чтение активности из Health Connect; на других платформах реализации нет. */
interface HealthActivityGateway {
    suspend fun availability(): HealthAvailability

    suspend fun readDay(day: LocalDate): Result<DayActivity>
}
