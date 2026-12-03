package dev.andre.nutritionist.presentation.statistics

import dev.andre.nutritionist.domain.model.DailyNutritionPoint
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionStatistics
import dev.andre.nutritionist.domain.model.StatisticsPeriod
import dev.andre.nutritionist.presentation.formatters.CountFormatter
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter
import kotlinx.datetime.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

class StatisticsUiStateMapper {

    fun map(state: StatisticsState): StatisticsUiState {
        val statistics = (state.content as? StatisticsState.Content.Success)?.statistics
        val isBounded = state.period != StatisticsPeriod.ALL_TIME
        return StatisticsUiState(
            period = state.period,
            rangeLabel = rangeLabel(state.period, statistics),
            isNavigationVisible = isBounded,
            canGoBack = isBounded && statistics != null,
            canGoForward = isBounded && statistics != null && statistics.to < statistics.today,
            hasNotifications = state.hasNotifications,
            content = when (val content = state.content) {
                StatisticsState.Content.Loading -> StatisticsUiState.Content.Loading
                StatisticsState.Content.Error ->
                    StatisticsUiState.Content.Error("Не удалось загрузить статистику")
                is StatisticsState.Content.Success -> success(state, content.statistics)
            },
        )
    }

    private fun success(state: StatisticsState, statistics: NutritionStatistics) =
        StatisticsUiState.Content.Success(
            calorieKpi = calorieKpi(statistics),
            spendingKpi = spendingKpi(statistics),
            chart = chart(state, statistics),
            expenses = expenses(statistics),
            macros = macros(state, statistics),
        )

    private fun rangeLabel(period: StatisticsPeriod, statistics: NutritionStatistics?): String = when {
        statistics == null -> if (period == StatisticsPeriod.ALL_TIME) "Всё время" else "…"
        else -> when (period) {
            StatisticsPeriod.WEEK -> DateFormatter.formatDateRange(statistics.from, statistics.to)
            StatisticsPeriod.MONTH -> DateFormatter.formatMonthTitle(statistics.from)
            StatisticsPeriod.ALL_TIME -> DateFormatter.formatDateRange(statistics.from, statistics.to)
        }
    }

    private fun calorieKpi(statistics: NutritionStatistics): StatisticsKpiUi {
        val summary = statistics.summary
        val target = summary.targetCaloriesPerDay
        val average = summary.averageCalories
        val (status, tone) = when {
            summary.activeDaysCount == 0 -> "Нет записей" to StatisticsTone.NEUTRAL
            target <= 0 -> "Норма не задана" to StatisticsTone.NEUTRAL
            abs(average - target) <= target * TARGET_TOLERANCE -> "В целевом окне" to StatisticsTone.GOOD
            average < target -> "Ниже нормы" to StatisticsTone.WARNING
            else -> "Выше нормы" to StatisticsTone.WARNING
        }
        return StatisticsKpiUi(
            value = if (summary.activeDaysCount > 0) calories(average) else NO_VALUE,
            unit = "ккал/д",
            statusLabel = status,
            tone = tone,
        )
    }

    private fun spendingKpi(statistics: NutritionStatistics): StatisticsKpiUi {
        val summary = statistics.summary
        val hasSpending = summary.activeDaysCount > 0 && summary.totalSpent > Money.ZERO
        val average = if (hasSpending) summary.totalSpent / summary.activeDaysCount.toLong() else Money.ZERO
        val (status, tone) = when {
            summary.activeDaysCount == 0 -> "Нет записей" to StatisticsTone.NEUTRAL
            !hasSpending -> "Нет цен" to StatisticsTone.NEUTRAL
            statistics.dailyBudget <= Money.ZERO -> "Бюджет не задан" to StatisticsTone.NEUTRAL
            average <= statistics.dailyBudget -> "В рамках лимита" to StatisticsTone.GOOD
            else -> "Выше лимита" to StatisticsTone.WARNING
        }
        return StatisticsKpiUi(
            value = if (hasSpending) wholeRubles(average) else NO_VALUE,
            unit = "₽/день",
            statusLabel = status,
            tone = tone,
        )
    }

    private fun chart(state: StatisticsState, statistics: NutritionStatistics): CalorieChartUi {
        val summary = statistics.summary
        val target = summary.targetCaloriesPerDay
        val isMonthly = statistics.period == StatisticsPeriod.ALL_TIME && statistics.days.size > MAX_DAILY_BARS
        val columns = if (isMonthly) monthColumns(statistics) else dayColumns(statistics)
        val scale = maxOf(
            target * TARGET_HEADROOM,
            (columns.maxOfOrNull { it.calories ?: 0 } ?: 0) * VALUE_HEADROOM,
            1.0,
        )
        val selected = columns.firstOrNull { it.date == state.selectedDate }
            ?: defaultSelection(columns, statistics.today)

        val bars = columns.map { column ->
            val value = column.calories
            CalorieBarUi(
                date = column.date,
                label = column.label,
                valueLabel = value?.let { calories(it) },
                heightFraction = when {
                    value != null -> (value / scale).toFloat().coerceIn(0f, 1f)
                    column.kind == CalorieBarKind.PLANNED -> PLANNED_PLACEHOLDER_HEIGHT
                    else -> 0f
                },
                kind = column.kind,
                isSelected = column === selected,
                description = column.description,
            )
        }

        val daysMet = statistics.days.count { it.isCalorieGoalMet && it.date <= statistics.today }
        val daysTotal = if (statistics.period == StatisticsPeriod.ALL_TIME) {
            summary.activeDaysCount
        } else {
            statistics.days.size
        }

        return CalorieChartUi(
            title = when {
                isMonthly -> "Калории по месяцам"
                else -> "Калории ${periodSuffix(statistics.period)}"
            },
            normValue = target.takeIf { it > 0 }?.let { "${calories(it)} ккал/день" },
            planShareLabel = if (target > 0 && summary.activeDaysCount > 0) {
                "${(summary.averageCalories * 100.0 / target).roundToInt()}% от плана"
            } else {
                null
            },
            targetLineLabel = target.takeIf { it > 0 }?.let { "Цель ${shortCalories(it)}" },
            targetFraction = target.takeIf { it > 0 }?.let { (it / scale).toFloat() },
            bars = bars,
            daysInNormValue = if (target > 0) "$daysMet из $daysTotal" else null,
            isDetailsExpanded = state.isDaysExpanded,
            details = details(statistics),
            hasRecords = summary.activeDaysCount > 0,
        )
    }

    private data class Column(
        val date: LocalDate,
        val label: String,
        val calories: Int?,
        val kind: CalorieBarKind,
        val description: String,
    )

    private fun dayColumns(statistics: NutritionStatistics): List<Column> {
        val days = statistics.days
        return days.mapIndexed { index, day ->
            val hasEntries = day.entriesCount > 0
            val kind = when {
                day.date > statistics.today -> CalorieBarKind.PLANNED
                hasEntries -> CalorieBarKind.DATA
                else -> CalorieBarKind.EMPTY
            }
            val title = DateFormatter.formatWeekDayTitle(day.date)
            Column(
                date = day.date,
                label = when {
                    days.size <= DAYS_IN_WEEK -> DateFormatter.weekDayShort(day.date)
                    index % DAYS_IN_WEEK == 0 -> day.date.day.toString()
                    else -> ""
                },
                calories = day.calories.takeIf { hasEntries },
                kind = kind,
                description = when {
                    hasEntries -> "$title: ${calories(day.calories)} ккал"
                    kind == CalorieBarKind.PLANNED -> "$title: день впереди"
                    else -> "$title: нет записей"
                },
            )
        }
    }

    private fun monthColumns(statistics: NutritionStatistics): List<Column> =
        statistics.days
            .groupBy { LocalDate(it.date.year, it.date.month, 1) }
            .entries
            .toList()
            .takeLast(MAX_MONTH_BARS)
            .map { (month, days) ->
                val logged = days.filter { it.entriesCount > 0 }
                val average = if (logged.isEmpty()) null else logged.map { it.calories }.average().roundToInt()
                val title = DateFormatter.formatMonthTitle(month)
                Column(
                    date = month,
                    label = DateFormatter.monthShort(month),
                    calories = average,
                    kind = if (average == null) CalorieBarKind.EMPTY else CalorieBarKind.DATA,
                    description = if (average == null) {
                        "$title: нет записей"
                    } else {
                        "$title: в среднем ${calories(average)} ккал"
                    },
                )
            }

    /** Сегодняшний столбец, а без записей за сегодня — последний столбец с данными. */
    private fun defaultSelection(columns: List<Column>, today: LocalDate): Column? =
        columns.firstOrNull { it.date == today && it.kind == CalorieBarKind.DATA }
            ?: columns.lastOrNull { it.kind == CalorieBarKind.DATA }

    private fun details(statistics: NutritionStatistics): List<StatisticsDayUi> =
        statistics.days
            .filter { it.entriesCount > 0 && it.date <= statistics.today }
            .asReversed()
            .take(MAX_DETAIL_ROWS)
            .map { day -> dayRow(day, statistics.summary.targetCaloriesPerDay) }

    private fun dayRow(day: DailyNutritionPoint, target: Int) = StatisticsDayUi(
        title = DateFormatter.formatWeekDayTitle(day.date),
        caloriesLabel = "${calories(day.calories)} ккал",
        spentLabel = if (day.spent > Money.ZERO) rubles(day.spent) else "без цены",
        tone = when {
            target <= 0 -> StatisticsTone.NEUTRAL
            day.isCalorieGoalMet -> StatisticsTone.GOOD
            else -> StatisticsTone.WARNING
        },
    )

    private fun expenses(statistics: NutritionStatistics): ExpensesUi {
        val summary = statistics.summary
        val spent = summary.totalSpent
        val previous = statistics.previousSpent
        val delta = if (previous != null && previous > Money.ZERO && spent > Money.ZERO) {
            ((spent.amountMinor - previous.amountMinor) * 100.0 / previous.amountMinor).roundToInt()
        } else {
            null
        }
        val limit = statistics.budgetLimit
        val budget = if (limit > Money.ZERO) {
            val isExceeded = spent > limit
            BudgetUi(
                limitLabel = "Лимит бюджета: ${rubles(limit)}",
                balanceLabel = if (isExceeded) {
                    "Превышен на ${rubles(spent - limit)}"
                } else {
                    "Осталось ${rubles(limit - spent)}"
                },
                usageFraction = (spent.amountMinor.toDouble() / limit.amountMinor).toFloat().coerceIn(0f, 1f),
                tone = if (isExceeded) StatisticsTone.WARNING else StatisticsTone.GOOD,
            )
        } else {
            null
        }
        val meals = MealType.entries.mapNotNull { type ->
            val value = summary.spentByMealType[type] ?: Money.ZERO
            // Плитка перекусов появляется, только если на них что-то потрачено.
            if (type == MealType.SNACK && value <= Money.ZERO) {
                null
            } else {
                MealSpendUi(title = mealTitle(type), value = rubles(value))
            }
        }
        return ExpensesUi(
            title = "Расходы ${periodSuffix(statistics.period)}",
            totalValue = rubles(spent),
            deltaLabel = delta?.let {
                val sign = if (it > 0) "+" else ""
                val previousName = if (statistics.period == StatisticsPeriod.MONTH) "прошлому" else "прошлой"
                "$sign$it% к $previousName"
            },
            deltaTone = when {
                delta == null -> StatisticsTone.NEUTRAL
                delta <= 0 -> StatisticsTone.GOOD
                else -> StatisticsTone.WARNING
            },
            budget = budget,
            meals = meals,
            unpricedNote = summary.unpricedEntriesCount.takeIf { it > 0 }?.let {
                val records = CountFormatter.plural(it.toLong(), "запись", "записи", "записей")
                "Без цены: $records, в сумме они не учтены"
            },
        )
    }

    private fun macros(state: StatisticsState, statistics: NutritionStatistics): MacrosUi {
        val summary = statistics.summary
        val rows = listOf(
            macroRow(MacroKind.PROTEINS, "Белки", summary.averageProteinsGrams, summary.targetProteinsPerDay),
            macroRow(MacroKind.FATS, "Жиры", summary.averageFatsGrams, summary.targetFatsPerDay),
            macroRow(MacroKind.CARBS, "Углеводы", summary.averageCarbsGrams, summary.targetCarbsPerDay),
        )
        return MacrosUi(
            title = if (statistics.period == StatisticsPeriod.WEEK) {
                "Баланс БЖУ за 7 дней"
            } else {
                "Баланс БЖУ ${periodSuffix(statistics.period)}"
            },
            summary = if (summary.activeDaysCount > 0) {
                // Как в макете, без пробела перед «г»: иначе единица переносится на отдельную строку.
                "Белки ${grams(summary.averageProteinsGrams)}г • " +
                    "Жиры ${grams(summary.averageFatsGrams)}г • " +
                    "Углеводы ${grams(summary.averageCarbsGrams)}г"
            } else {
                "Нет записей за период"
            },
            isExpanded = state.isMacrosExpanded,
            rows = rows,
        )
    }

    private fun macroRow(kind: MacroKind, title: String, average: Double, target: Double) = MacroRowUi(
        kind = kind,
        title = title,
        valueLabel = if (target > 0.0) {
            "${grams(average)} из ${grams(target)} г в день"
        } else {
            "${grams(average)} г в день"
        },
        progress = if (target > 0.0) (average / target).toFloat().coerceIn(0f, 1f) else 0f,
    )

    private fun periodSuffix(period: StatisticsPeriod): String = when (period) {
        StatisticsPeriod.WEEK -> "за неделю"
        StatisticsPeriod.MONTH -> "за месяц"
        StatisticsPeriod.ALL_TIME -> "за всё время"
    }

    private fun mealTitle(type: MealType): String = when (type) {
        MealType.BREAKFAST -> "Завтраки"
        MealType.LUNCH -> "Обеды"
        MealType.DINNER -> "Ужины"
        MealType.SNACK -> "Перекусы"
    }

    private fun calories(value: Int): String = NutritionFormatter.formatCaloriesNumber(value.toDouble())

    /** «2,4k» для значений от тысячи. */
    private fun shortCalories(value: Int): String {
        if (value < 1000) return value.toString()
        val tenths = (value / 100.0).roundToInt()
        val fraction = tenths % 10
        return if (fraction == 0) "${tenths / 10}k" else "${tenths / 10},${fraction}k"
    }

    private fun grams(value: Double): String = NutritionFormatter.formatCaloriesNumber(value)

    private fun wholeRubles(money: Money): String =
        NutritionFormatter.formatCaloriesNumber(money.toRubles().roundToLong().toDouble())

    private fun rubles(money: Money): String = "${wholeRubles(money)} ₽"

    private companion object {
        const val NO_VALUE = "—"
        const val TARGET_TOLERANCE = 0.10
        const val DAYS_IN_WEEK = 7
        const val MAX_DAILY_BARS = 31
        const val MAX_MONTH_BARS = 12
        const val MAX_DETAIL_ROWS = 60
        const val TARGET_HEADROOM = 1.15
        const val VALUE_HEADROOM = 1.12
        const val PLANNED_PLACEHOLDER_HEIGHT = 0.4f
    }
}
