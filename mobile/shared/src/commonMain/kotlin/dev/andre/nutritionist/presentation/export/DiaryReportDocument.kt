package dev.andre.nutritionist.presentation.export

/** Готовый к печати отчёт: только строки и доли, рисует его платформа. */
data class DiaryReportDocument(
    val fileName: String,
    val title: String,
    val subtitle: String,
    val tiles: List<ReportTile>,
    val chart: ReportChart,
    val tables: List<ReportTable>,
    val footer: String,
)

data class ReportTile(val label: String, val value: String, val note: String = "")

data class ReportChart(
    val title: String,
    val caption: String,
    val bars: List<ReportBar>,
    /** Высота линии цели от 0 до 1; null — цель не задана. */
    val targetFraction: Float?,
)

data class ReportBar(val label: String, val valueLabel: String, val fraction: Float, val isWithinGoal: Boolean)

/** [weight] — доля ширины таблицы, числа прижимаются к правому краю. */
data class ReportColumn(val title: String, val weight: Float, val isNumeric: Boolean = false)

data class ReportTable(
    val title: String,
    val summary: String,
    val columns: List<ReportColumn>,
    val rows: List<List<String>>,
)
