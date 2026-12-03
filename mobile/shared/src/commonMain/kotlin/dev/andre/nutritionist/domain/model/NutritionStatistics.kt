package dev.andre.nutritionist.domain.model

import kotlinx.datetime.LocalDate

/** Период экрана статистики. */
enum class StatisticsPeriod {
    WEEK,
    MONTH,
    ALL_TIME,
}

/**
 * Статистика выбранного периода.
 *
 * [summary] построена только по прошедшей части периода, включая сегодняшний день, чтобы
 * запланированные на будущее записи не искажали средние значения. [days] содержит все дни периода.
 */
data class NutritionStatistics(
    val period: StatisticsPeriod,
    val today: LocalDate,
    val summary: PeriodAnalytics,
    val days: List<DailyNutritionPoint>,
    /** Бюджет на весь период; ноль, если бюджет не задан. */
    val budgetLimit: Money,
    val dailyBudget: Money,
    /** Расходы за столько же дней предыдущего периода; null, если сравнивать не с чем. */
    val previousSpent: Money?,
) {
    val from: LocalDate get() = days.first().date
    val to: LocalDate get() = days.last().date
}
