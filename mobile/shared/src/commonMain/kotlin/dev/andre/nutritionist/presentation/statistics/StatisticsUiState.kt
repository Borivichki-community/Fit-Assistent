package dev.andre.nutritionist.presentation.statistics

import dev.andre.nutritionist.domain.model.StatisticsPeriod
import kotlinx.datetime.LocalDate

/** Смысл подписи: цвет выбирает интерфейс. */
enum class StatisticsTone {
    GOOD,
    WARNING,
    NEUTRAL,
}

enum class CalorieBarKind {
    /** День или месяц с записями. */
    DATA,

    /** Прошедший день без записей. */
    EMPTY,

    /** Будущий день периода. */
    PLANNED,
}

data class StatisticsUiState(
    val period: StatisticsPeriod,
    val rangeLabel: String,
    val isNavigationVisible: Boolean,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    val hasNotifications: Boolean,
    val content: Content,
) {
    sealed interface Content {
        data object Loading : Content

        data class Error(val message: String) : Content

        data class Success(
            val calorieKpi: StatisticsKpiUi,
            val spendingKpi: StatisticsKpiUi,
            val chart: CalorieChartUi,
            val expenses: ExpensesUi,
            val macros: MacrosUi,
        ) : Content
    }
}

data class StatisticsKpiUi(
    val value: String,
    val unit: String,
    val statusLabel: String,
    val tone: StatisticsTone,
)

data class CalorieChartUi(
    val title: String,
    /** Дневная норма калорий; null, если норма не задана. */
    val normValue: String?,
    val planShareLabel: String?,
    val targetLineLabel: String?,
    /** Высота линии цели в долях высоты графика. */
    val targetFraction: Float?,
    val bars: List<CalorieBarUi>,
    val daysInNormValue: String?,
    val isDetailsExpanded: Boolean,
    val details: List<StatisticsDayUi>,
    val hasRecords: Boolean,
)

data class CalorieBarUi(
    val date: LocalDate,
    /** Подпись под столбцом; пустая, когда столбцов слишком много для подписи каждого. */
    val label: String,
    val valueLabel: String?,
    val heightFraction: Float,
    val kind: CalorieBarKind,
    val isSelected: Boolean,
    val description: String,
)

data class StatisticsDayUi(
    val title: String,
    val caloriesLabel: String,
    val spentLabel: String,
    val tone: StatisticsTone,
)

data class ExpensesUi(
    val title: String,
    val totalValue: String,
    val deltaLabel: String?,
    val deltaTone: StatisticsTone,
    val budget: BudgetUi?,
    val meals: List<MealSpendUi>,
    val unpricedNote: String?,
)

data class BudgetUi(
    val limitLabel: String,
    val balanceLabel: String,
    val usageFraction: Float,
    val tone: StatisticsTone,
)

data class MealSpendUi(
    val title: String,
    val value: String,
)

data class MacrosUi(
    val title: String,
    val summary: String,
    val isExpanded: Boolean,
    val rows: List<MacroRowUi>,
)

data class MacroRowUi(
    val kind: MacroKind,
    val title: String,
    val valueLabel: String,
    val progress: Float,
)

enum class MacroKind {
    PROTEINS,
    FATS,
    CARBS,
}
