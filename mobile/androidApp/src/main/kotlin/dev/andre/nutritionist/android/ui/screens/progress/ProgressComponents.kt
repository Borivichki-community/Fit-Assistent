package dev.andre.nutritionist.android.ui.screens.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitChoiceChip
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.ProgressMetric
import dev.andre.nutritionist.presentation.progress.ProgressChartUi
import dev.andre.nutritionist.presentation.progress.ProgressDayUi
import dev.andre.nutritionist.presentation.progress.ProgressUiState

/** Строка о том, что показаны сохранённые замеры, с повторной попыткой. */
@Composable
internal fun ProgressNotice(notice: String, isRefreshing: Boolean, onRefresh: (() -> Unit)?) {
    Column {
        Text(notice, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (onRefresh != null) {
            TextButton(onClick = onRefresh, enabled = !isRefreshing) {
                Text(stringResource(R.string.progress_refresh))
            }
        }
    }
}

/** Последние значения с изменением; выбранный показатель рисуется на графике. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProgressDynamics(
    content: ProgressUiState.Content.Success,
    onMetricSelected: (ProgressMetric) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
            content.metrics.forEach { metric ->
                FitChoiceChip(
                    label = "${metric.title}: ${metric.valueLabel}",
                    selected = metric.isSelected,
                    onClick = { onMetricSelected(metric.metric) },
                    modifier = Modifier.testTag("progress_metric_${metric.metric.name}"),
                )
            }
        }
        content.metrics.firstOrNull { it.isSelected }?.changeLabel?.let {
            Text(it, style = MaterialTheme.typography.labelLarge, color = FitThemeTokens.colors.emeraldAccent)
        }
        content.chart?.let { ProgressChart(it) }
        content.chartHint?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ProgressChart(chart: ProgressChartUi) {
    val line = FitThemeTokens.colors.emeraldAccent
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(modifier = Modifier.fillMaxWidth().padding(Spacing.medium).testTag("progress_chart")) {
            Text(chart.maxLabel, style = labelStyle, color = labelColor)
            Canvas(modifier = Modifier.fillMaxWidth().height(140.dp).padding(vertical = Spacing.small)) {
                val radius = 4.dp.toPx()
                val width = size.width - radius * 2
                val height = size.height - radius * 2
                val points = chart.points.map { Offset(radius + it.x * width, radius + (1f - it.y) * height) }
                listOf(radius, radius + height).forEach { y ->
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                val path = Path()
                points.forEachIndexed { index, point ->
                    if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                }
                drawPath(
                    path = path,
                    color = line,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                points.forEach { drawCircle(line, radius, it) }
            }
            Text(chart.minLabel, style = labelStyle, color = labelColor)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(chart.fromLabel, style = labelStyle, color = labelColor)
                Text(chart.toLabel, style = labelStyle, color = labelColor)
            }
        }
    }
}

/** Замеры одного дня; [onClick] есть только у своих замеров. */
@Composable
internal fun ProgressDayCard(day: ProgressDayUi, onClick: (() -> Unit)?) {
    val modifier = Modifier.fillMaxWidth().testTag("progress_day_${day.day}")
    val shape = RoundedCornerShape(20.dp)
    val color = MaterialTheme.colorScheme.surfaceContainer
    val body: @Composable () -> Unit = {
        Row(modifier = Modifier.padding(Spacing.medium), verticalAlignment = Alignment.CenterVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(day.dateLabel, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                day.valuesLabel?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                day.comment?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (onClick == null) {
        Surface(modifier = modifier, shape = shape, color = color, content = body)
    } else {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = color, content = body)
    }
}
