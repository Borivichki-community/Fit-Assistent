package dev.andre.nutritionist.presentation.progress

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.ProgressEntry
import dev.andre.nutritionist.domain.model.ProgressMetric
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil

data class ProgressMetricUi(
    val metric: ProgressMetric,
    val title: String,
    val valueLabel: String,
    /** Изменение с первой отметки; null, пока отметка одна или их нет. */
    val changeLabel: String?,
    val isSelected: Boolean,
)

/** Точка графика в долях ширины и высоты; [y] растёт вверх. */
data class ProgressPointUi(val x: Float, val y: Float)

data class ProgressChartUi(
    val title: String,
    val points: List<ProgressPointUi>,
    val minLabel: String,
    val maxLabel: String,
    val fromLabel: String,
    val toLabel: String,
)

data class ProgressDayUi(
    val day: LocalDate,
    val dateLabel: String,
    val valuesLabel: String?,
    val comment: String?,
)

data class ProgressFieldUi(val metric: ProgressMetric, val label: String, val value: String)

data class ProgressEditorUi(
    val dayLabel: String,
    val dayUtcMillis: Long,
    /** Позже этого дня отмечать нельзя. */
    val todayUtcMillis: Long,
    val fields: List<ProgressFieldUi>,
    val comment: String,
    val error: String?,
    val canDelete: Boolean,
    val canEdit: Boolean,
)

data class ProgressUiState(
    val content: Content = Content.Loading,
    val notice: String? = null,
    val isRefreshing: Boolean = false,
    val canEdit: Boolean = false,
    val editor: ProgressEditorUi? = null,
) {
    sealed interface Content {
        data object Loading : Content
        data class Empty(val message: String) : Content
        data class Success(
            val metrics: List<ProgressMetricUi>,
            val chart: ProgressChartUi?,
            val chartHint: String?,
            val days: List<ProgressDayUi>,
        ) : Content
    }
}

class ProgressUiStateMapper : UiStateMapper<ProgressState, ProgressUiState> {

    override fun map(state: ProgressState): ProgressUiState = ProgressUiState(
        content = when (state.content) {
            ProgressState.Content.Loading -> ProgressUiState.Content.Loading
            ProgressState.Content.Loaded -> if (state.entries.isEmpty()) {
                ProgressUiState.Content.Empty(
                    if (state.isOwn) {
                        "Отмечайте вес и объёмы по дням — тренер увидит, как они меняются"
                    } else {
                        "Клиент ещё не отмечал замеры"
                    },
                )
            } else {
                success(state)
            }
        },
        notice = state.notice,
        isRefreshing = state.isRefreshing,
        canEdit = state.isOwn,
        editor = state.editor?.let { editor(state, it) },
    )

    private fun success(state: ProgressState): ProgressUiState.Content.Success {
        val series = ProgressMetric.entries.associateWith { metric -> series(state.entries, metric) }
        val measured = ProgressMetric.entries.filter { series.getValue(it).isNotEmpty() }
        val selected = state.metric.takeIf { it in measured } ?: measured.firstOrNull()
        val points = selected?.let { series.getValue(it) }.orEmpty()
        return ProgressUiState.Content.Success(
            metrics = measured.map { metric ->
                val values = series.getValue(metric)
                val (firstDay, first) = values.first()
                val latest = values.last().second
                ProgressMetricUi(
                    metric = metric,
                    title = ProgressNumberFormatter.title(metric),
                    valueLabel = ProgressNumberFormatter.withUnit(metric, latest),
                    changeLabel = if (values.size < 2) {
                        null
                    } else {
                        change(metric, latest - first) + " с ${date(firstDay, state.today)}"
                    },
                    isSelected = metric == selected,
                )
            },
            chart = if (selected != null && points.size >= 2) chart(selected, points, state.today) else null,
            chartHint = if (selected != null && points.size < 2) "График появится после второй отметки" else null,
            days = state.entries.map { entry -> day(entry, state.today) },
        )
    }

    /** Значения показателя по возрастанию дат. */
    private fun series(entries: List<ProgressEntry>, metric: ProgressMetric): List<Pair<LocalDate, Double>> =
        entries.mapNotNull { entry -> entry.valueOf(metric)?.let { entry.day to it } }.sortedBy { it.first }

    private fun change(metric: ProgressMetric, difference: Double): String {
        val formatted = ProgressNumberFormatter.format(difference)
        return when {
            formatted == "0" -> "Без изменений"
            difference > 0 -> "+$formatted ${ProgressNumberFormatter.unit(metric)}"
            else -> "$formatted ${ProgressNumberFormatter.unit(metric)}"
        }
    }

    private fun chart(metric: ProgressMetric, points: List<Pair<LocalDate, Double>>, today: LocalDate): ProgressChartUi {
        val from = points.first().first
        val to = points.last().first
        val min = points.minOf { it.second }
        val max = points.maxOf { it.second }
        val width = from.daysUntil(to).toFloat()
        val height = (max - min).toFloat()
        return ProgressChartUi(
            title = ProgressNumberFormatter.title(metric),
            points = points.map { (day, value) ->
                ProgressPointUi(
                    x = if (width > 0f) from.daysUntil(day) / width else 0f,
                    // Ровный ряд рисуется посередине.
                    y = if (height > 0f) (value - min).toFloat() / height else 0.5f,
                )
            },
            minLabel = ProgressNumberFormatter.withUnit(metric, min),
            maxLabel = ProgressNumberFormatter.withUnit(metric, max),
            fromLabel = date(from, today),
            toLabel = date(to, today),
        )
    }

    private fun day(entry: ProgressEntry, today: LocalDate) = ProgressDayUi(
        day = entry.day,
        dateLabel = if (entry.day == today) "Сегодня, ${date(entry.day, today)}" else date(entry.day, today),
        valuesLabel = ProgressMetric.entries
            .mapNotNull { metric ->
                entry.valueOf(metric)?.let {
                    "${ProgressNumberFormatter.title(metric)} ${ProgressNumberFormatter.withUnit(metric, it)}"
                }
            }
            .joinToString(" · ")
            .takeIf { it.isNotEmpty() },
        comment = entry.comment.takeIf { it.isNotBlank() },
    )

    private fun editor(state: ProgressState, editor: ProgressState.Editor) = ProgressEditorUi(
        dayLabel = date(editor.day, state.today),
        dayUtcMillis = utcMillis(editor.day),
        todayUtcMillis = utcMillis(state.today),
        fields = ProgressMetric.entries.map { metric ->
            ProgressFieldUi(
                metric = metric,
                label = "${ProgressNumberFormatter.title(metric)}, ${ProgressNumberFormatter.unit(metric)}",
                value = editor.values[metric].orEmpty(),
            )
        },
        comment = editor.comment,
        error = editor.error,
        canDelete = editor.isStored && !editor.isSaving,
        canEdit = !editor.isSaving,
    )

    /** Год пишется, только если он не текущий. */
    private fun date(day: LocalDate, today: LocalDate): String =
        DateFormatter.formatDayMonth(day) + if (day.year == today.year) "" else " ${day.year}"

    private fun utcMillis(day: LocalDate): Long = day.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
}
