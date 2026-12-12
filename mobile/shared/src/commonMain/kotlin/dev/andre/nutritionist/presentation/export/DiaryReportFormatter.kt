package dev.andre.nutritionist.presentation.export

import dev.andre.nutritionist.domain.model.DiaryReport
import dev.andre.nutritionist.domain.model.DiaryReportDay
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.PeriodAnalytics
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import dev.andre.nutritionist.presentation.formatters.MoneyFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter
import kotlinx.datetime.TimeZone

/** Превращает отчёт о питании в строки для печати. Идентификаторы и почта в документ не попадают. */
class DiaryReportFormatter(
    private val timeZoneProvider: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {

    fun format(report: DiaryReport, userName: String?): DiaryReportDocument {
        val analytics = report.analytics
        val range = DateFormatter.formatDateRange(analytics.fromDate, analytics.toDate)
        return DiaryReportDocument(
            fileName = "fitapp-${analytics.fromDate}-${analytics.toDate}.pdf",
            title = if (report.exercises.isEmpty() && report.progress.isEmpty()) "Дневник питания" else "Дневник питания, тренировок и прогресса",
            subtitle = listOfNotNull(range, userName?.trim()?.takeIf { it.isNotEmpty() }).joinToString(" · "),
            tiles = tiles(report),
            chart = chart(report),
            tables = buildList {
                add(spendingByMeal(analytics))
                add(frequentDishes(report))
                if (report.exercises.isNotEmpty()) add(exercisesTable(report.exercises))
                if (report.progress.isNotEmpty()) add(progressTable(report.progress))
                report.days.forEach { add(dayTable(it)) }
            },
            footer = buildString {
                append("Составлено ${DateFormatter.formatDayMonth(report.createdOn)} ${report.createdOn.year} в FitApp.")
                if (analytics.unpricedEntriesCount > 0) {
                    append(" Записи без цены (${analytics.unpricedEntriesCount}) не входят в расходы.")
                }
            },
        )
    }

    private fun tiles(report: DiaryReport): List<ReportTile> {
        val analytics = report.analytics
        val activeDays = analytics.activeDaysCount
        val spentPerDay = Money.fromMinor(
            if (activeDays > 0) analytics.totalSpent.amountMinor / activeDays else 0L,
        )
        return listOf(
            ReportTile("Дней с записями", "$activeDays из ${analytics.daysCount}"),
            ReportTile(
                label = "Калорий в день",
                value = NutritionFormatter.formatCalories(analytics.averageCalories.toDouble()),
                note = if (analytics.targetCaloriesPerDay > 0) {
                    "цель ${NutritionFormatter.formatCalories(analytics.targetCaloriesPerDay.toDouble())}"
                } else {
                    "в среднем"
                },
            ),
            ReportTile(
                label = "Б / Ж / У в день",
                value = listOf(
                    analytics.averageProteinsGrams,
                    analytics.averageFatsGrams,
                    analytics.averageCarbsGrams,
                ).joinToString(" / ") { grams(it) } + " г",
                note = "в среднем",
            ),
            ReportTile(
                label = "Потрачено",
                value = MoneyFormatter.format(analytics.totalSpent),
                note = if (analytics.budgetLimit > Money.ZERO) {
                    "бюджет ${MoneyFormatter.format(analytics.budgetLimit)} (${analytics.budgetUsagePercent}%)"
                } else {
                    "бюджет не задан"
                },
            ),
            ReportTile("Расходы в день", MoneyFormatter.format(spentPerDay), "по дням с записями"),
            if (analytics.targetCaloriesPerDay > 0) {
                ReportTile(
                    label = "Дней в норме",
                    value = "${report.days.count { it.totals.isCalorieGoalMet }} из $activeDays",
                    note = "калории в пределах 10% от цели",
                )
            } else {
                ReportTile("Всего калорий", NutritionFormatter.formatCalories(analytics.totalCalories.toDouble()))
            },
        )
    }

    private fun chart(report: DiaryReport): ReportChart {
        val analytics = report.analytics
        val shown = analytics.dailyBreakdown.takeLast(CHART_DAYS)
        val target = analytics.targetCaloriesPerDay
        val top = maxOf(shown.maxOfOrNull { it.calories } ?: 0, target).coerceAtLeast(1)
        return ReportChart(
            title = "Калории по дням",
            caption = listOfNotNull(
                "Последние $CHART_DAYS дней".takeIf { analytics.dailyBreakdown.size > CHART_DAYS },
                "зелёные столбцы — в пределах нормы, линия — цель".takeIf { target > 0 },
            ).joinToString("; "),
            bars = shown.map {
                ReportBar(
                    label = it.date.day.toString(),
                    valueLabel = if (it.calories > 0) it.calories.toString() else "",
                    fraction = it.calories.toFloat() / top,
                    isWithinGoal = it.isCalorieGoalMet,
                )
            },
            targetFraction = if (target > 0) target.toFloat() / top else null,
        )
    }

    private fun spendingByMeal(analytics: PeriodAnalytics): ReportTable = ReportTable(
        title = "Расходы по приёмам пищи",
        summary = "",
        columns = listOf(ReportColumn("Приём пищи", 3f), ReportColumn("Сумма", 1f, isNumeric = true)),
        rows = MealType.entries.map {
            listOf(mealLabel(it), MoneyFormatter.format(analytics.spentByMealType[it] ?: Money.ZERO))
        },
    )

    private fun frequentDishes(report: DiaryReport): ReportTable = ReportTable(
        title = "Чаще всего ели",
        summary = "",
        columns = listOf(
            ReportColumn("Блюдо", 4f),
            ReportColumn("Раз", 0.6f, isNumeric = true),
            ReportColumn("Потрачено", 1.2f, isNumeric = true),
        ),
        rows = report.frequentDishes.map { listOf(it.name, it.times.toString(), costLabel(it.spent)) },
    )

    private fun dayTable(day: DiaryReportDay): ReportTable {
        val totals = day.totals
        return ReportTable(
            title = "${DateFormatter.formatDate(totals.date)} ${totals.date.year}",
            summary = listOfNotNull(
                NutritionFormatter.formatCalories(totals.calories.toDouble()),
                "Б ${grams(totals.proteinsGrams)} г",
                "Ж ${grams(totals.fatsGrams)} г",
                "У ${grams(totals.carbsGrams)} г",
                totals.spent.takeIf { it > Money.ZERO }?.let { MoneyFormatter.format(it) },
            ).joinToString(" · "),
            columns = listOf(
                ReportColumn("Время", 0.8f),
                ReportColumn("Приём", 1.1f),
                ReportColumn("Блюдо", 3.2f),
                ReportColumn("Вес, г", 0.8f, isNumeric = true),
                ReportColumn("ккал", 0.7f, isNumeric = true),
                ReportColumn("Б", 0.6f, isNumeric = true),
                ReportColumn("Ж", 0.6f, isNumeric = true),
                ReportColumn("У", 0.6f, isNumeric = true),
                ReportColumn("Цена", 1f, isNumeric = true),
            ),
            rows = day.records.map { record ->
                listOf(
                    DateFormatter.formatTime(record.recordedAt.toEpochMilliseconds(), timeZoneProvider()),
                    mealLabel(record.mealType),
                    record.nameSnapshot.replace('\n', ' ').trim(),
                    grams(record.weightGrams),
                    NutritionFormatter.formatCaloriesNumber(record.nutrition.calories),
                    grams(record.nutrition.proteins),
                    grams(record.nutrition.fats),
                    grams(record.nutrition.carbs),
                    costLabel(record.cost ?: Money.ZERO),
                )
            },
        )
    }

    private fun exercisesTable(records: List<dev.andre.nutritionist.domain.model.ExerciseRecord>): ReportTable = ReportTable(
        title = "Упражнения",
        summary = listOf(
            "${records.size} записей",
            "${records.sumOf { it.minutes }} мин",
            "${records.sumOf { it.caloriesBurned }} ккал",
        ).joinToString(" · "),
        columns = listOf(
            ReportColumn("Дата", 1f),
            ReportColumn("Упражнение", 3f),
            ReportColumn("Подходы", 2.4f),
            ReportColumn("Мин", 0.6f, isNumeric = true),
            ReportColumn("ккал", 0.7f, isNumeric = true),
        ),
        rows = records.map { record ->
            listOf(
                DateFormatter.formatDate(record.day),
                record.name.replace('\n', ' ').trim(),
                record.sets.takeIf { it.isNotEmpty() }?.joinToString(", ") { set ->
                    if (set.weightKg > 0.0) "${set.reps}×${dev.andre.nutritionist.presentation.exercises.ExerciseLabels.weight(set.weightKg)}" else "${set.reps}"
                } ?: "—",
                record.minutes.toString(),
                record.caloriesBurned.toString(),
            )
        },
    )

    private fun progressTable(entries: List<dev.andre.nutritionist.domain.model.ProgressEntry>): ReportTable = ReportTable(
        title = "Мой прогресс",
        summary = listOfNotNull(
            entries.firstNotNullOfOrNull { it.weightKg }?.let { first ->
                entries.lastNotNullOf { it.weightKg }?.let { last -> "вес ${decimal(first)} → ${decimal(last)} кг" }
            },
        ).joinToString(" · "),
        columns = listOf(
            ReportColumn("Дата", 1f),
            ReportColumn("Вес, кг", 0.8f, isNumeric = true),
            ReportColumn("Талия", 0.8f, isNumeric = true),
            ReportColumn("Бёдра", 0.8f, isNumeric = true),
            ReportColumn("Грудь", 0.8f, isNumeric = true),
            ReportColumn("Заметка", 3f),
        ),
        rows = entries.map { entry ->
            listOf(
                DateFormatter.formatDate(entry.day),
                entry.weightKg?.let(::decimal) ?: "—",
                entry.waistCm?.let(::decimal) ?: "—",
                entry.hipsCm?.let(::decimal) ?: "—",
                entry.chestCm?.let(::decimal) ?: "—",
                entry.comment.replace('\n', ' ').trim(),
            )
        },
    )

    private fun <T, R : Any> List<T>.lastNotNullOf(selector: (T) -> R?): R? = asReversed().firstNotNullOfOrNull(selector)

    private fun decimal(value: Double): String {
        val tenths = kotlin.math.round(value * 10).toLong()
        return if (tenths % 10 == 0L) (tenths / 10).toString() else "${tenths / 10},${kotlin.math.abs(tenths % 10)}"
    }

    private fun costLabel(cost: Money): String = if (cost > Money.ZERO) MoneyFormatter.format(cost) else "—"

    private fun grams(value: Double): String = NutritionFormatter.formatGram(value).removeSuffix(" г")

    private fun mealLabel(meal: MealType): String = when (meal) {
        MealType.BREAKFAST -> "Завтрак"
        MealType.LUNCH -> "Обед"
        MealType.DINNER -> "Ужин"
        MealType.SNACK -> "Перекус"
    }

    private companion object {
        const val CHART_DAYS = 31
    }
}
