package dev.andre.nutritionist.domain.model

import kotlinx.datetime.LocalDate

/** За какой срок собирается отчёт; [days] — сколько последних дней, null — всё время. */
enum class ReportPeriod(val days: Int?) {
    WEEK(7),
    MONTH(30),
    ALL_TIME(null),
}

/** День отчёта: итог и записи в порядке приёмов пищи и времени. */
data class DiaryReportDay(
    val totals: DailyNutritionPoint,
    val records: List<MealRecord>,
)

data class FrequentDish(
    val name: String,
    val times: Int,
    val spent: Money,
)

/** Что пользователь ел за период, сколько это стоило и как соотносится с целями. */
data class DiaryReport(
    val createdOn: LocalDate,
    val analytics: PeriodAnalytics,
    /** Только дни, в которые есть записи. */
    val days: List<DiaryReportDay>,
    val frequentDishes: List<FrequentDish>,
    /** Упражнения периода по дням. */
    val exercises: List<ExerciseRecord> = emptyList(),
    /** Замеры «Моего прогресса» за период. */
    val progress: List<ProgressEntry> = emptyList(),
)
