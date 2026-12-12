package dev.andre.nutritionist.android.ui.screens.statistics

import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.statistics.CalorieBarKind
import dev.andre.nutritionist.presentation.statistics.CalorieBarUi
import dev.andre.nutritionist.presentation.statistics.CalorieChartUi
import dev.andre.nutritionist.presentation.statistics.StatisticsDayUi
import dev.andre.nutritionist.presentation.statistics.StatisticsEvent

/** Высота области столбцов и запас над ней под подсказку выбранного столбца. */
private val BarAreaHeight: Dp = 140.dp
private val TooltipSpace: Dp = 26.dp
private val TargetRowHeight: Dp = 14.dp
private const val DAYS_IN_WEEK = 7

@Composable
internal fun CalorieChartCard(
    chart: CalorieChartUi,
    onEvent: (StatisticsEvent.Ui) -> Unit,
) {
    val accent = FitThemeTokens.colors.emeraldAccent
    StatisticsCard(modifier = Modifier.testTag("statistics_chart")) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatisticsCardHeader(
                title = chart.title,
                captionPrefix = stringResource(R.string.statistics_norm),
                captionValue = chart.normValue ?: stringResource(R.string.statistics_norm_missing),
                captionAccent = accent,
                // В макете отметка плана набрана прописными.
                chip = chart.planShareLabel?.uppercase(),
                chipColor = accent,
            )
            Bars(chart, onSelect = { onEvent(StatisticsEvent.Ui.BarSelected(it.date)) })
            if (!chart.hasRecords) {
                Text(
                    text = stringResource(R.string.statistics_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = FitThemeTokens.colors.glassBorderLevel2)
            ChartFooter(chart, onToggle = { onEvent(StatisticsEvent.Ui.DaysToggled) })
            AnimatedVisibility(visible = chart.isDetailsExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                    chart.details.forEach { DayRow(it) }
                }
            }
        }
    }
}

@Composable
private fun Bars(
    chart: CalorieChartUi,
    onSelect: (CalorieBarUi) -> Unit,
) {
    val isDense = chart.bars.size > DAYS_IN_WEEK * 2
    val gap = when {
        isDense -> 2.dp
        chart.bars.size > DAYS_IN_WEEK -> 6.dp
        else -> 10.dp
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        val targetFraction = chart.targetFraction
        val targetLabel = chart.targetLineLabel
        if (targetFraction != null && targetLabel != null) {
            // Подпись цели стоит над графиком, чтобы не перекрывать столбцы.
            Text(
                text = targetLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().height(TargetRowHeight),
            )
        }
        Box(modifier = Modifier.fillMaxWidth().height(BarAreaHeight + TooltipSpace)) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.Bottom,
            ) {
                chart.bars.forEachIndexed { index, bar ->
                    Bar(
                        bar = bar,
                        isDense = isDense,
                        showPlannedText = chart.bars.size <= DAYS_IN_WEEK,
                        onClick = { onSelect(bar) },
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("statistics_bar_$index"),
                    )
                }
            }
            if (targetFraction != null) {
                val lineColor = MaterialTheme.colorScheme.outline
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .align(Alignment.BottomStart)
                        .offset(y = -BarAreaHeight * targetFraction.coerceIn(0f, 1f)),
                ) {
                    drawLine(
                        color = lineColor,
                        start = Offset.Zero,
                        end = Offset(size.width, 0f),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            chart.bars.forEach { bar ->
                Text(
                    text = bar.label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (bar.isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = if (isDense) 10.sp else 12.sp,
                    ),
                    color = if (bar.isSelected) {
                        FitThemeTokens.colors.emeraldAccent
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    softWrap = false,
                    modifier = Modifier.weight(1f).wrapContentWidth(unbounded = true),
                )
            }
        }
    }
}

@Composable
private fun Bar(
    bar: CalorieBarUi,
    isDense: Boolean,
    showPlannedText: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = FitThemeTokens.colors.emeraldAccent
    val height by animateFloatAsState(targetValue = bar.heightFraction, label = "bar")
    // Выбранный день (в том числе из календаря прогресса) заметно крупнее соседей.
    val scale by animateFloatAsState(targetValue = if (bar.isSelected) 1.25f else 1f, label = "barScale")
    val shape = RoundedCornerShape(
        topStart = if (isDense) 3.dp else 10.dp,
        topEnd = if (isDense) 3.dp else 10.dp,
        bottomStart = 2.dp,
        bottomEnd = 2.dp,
    )
    Column(
        modifier = modifier
            .graphicsLayer(scaleX = scale, scaleY = scale, transformOrigin = TransformOrigin(0.5f, 1f))
            .zIndex(if (bar.isSelected) 1f else 0f)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = bar.description
                selected = bar.isSelected
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        val value = bar.valueLabel
        if (bar.isSelected && value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onPrimary,
                softWrap = false,
                modifier = Modifier
                    .padding(bottom = Spacing.extraSmall)
                    .wrapContentWidth(unbounded = true)
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        val barModifier = Modifier.fillMaxWidth().height(maxOf(BarAreaHeight * height, 4.dp))
        when (bar.kind) {
            CalorieBarKind.DATA -> Box(
                modifier = barModifier
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            if (bar.isSelected) {
                                listOf(accent.copy(alpha = 0.65f), accent)
                            } else {
                                listOf(accent.copy(alpha = 0.75f), accent.copy(alpha = 0.35f))
                            },
                        ),
                    )
                    .then(if (bar.isSelected) Modifier.border(1.dp, accent, shape) else Modifier),
            )

            CalorieBarKind.EMPTY -> Box(
                modifier = barModifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )

            CalorieBarKind.PLANNED -> {
                val outline = MaterialTheme.colorScheme.outlineVariant
                Box(
                    modifier = barModifier
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .drawBehind {
                            drawRoundRect(
                                color = outline,
                                cornerRadius = CornerRadius(8.dp.toPx()),
                                style = Stroke(
                                    width = 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                                ),
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (showPlannedText) {
                        Text(
                            text = stringResource(R.string.statistics_planned),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = MaterialTheme.colorScheme.outline,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartFooter(
    chart: CalorieChartUi,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Spacing.extraSmall),
        ) {
            val daysInNorm = chart.daysInNormValue
            if (daysInNorm != null) {
                Text(
                    text = stringResource(R.string.statistics_days_in_norm),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = daysInNorm,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (chart.details.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggle)
                    .padding(horizontal = Spacing.small, vertical = Spacing.extraSmall)
                    .testTag("statistics_details_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.extraSmall),
            ) {
                Text(
                    text = stringResource(
                        if (chart.isDetailsExpanded) R.string.statistics_hide else R.string.statistics_details,
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = FitThemeTokens.colors.emeraldAccent,
                )
                Icon(
                    imageVector = if (chart.isDetailsExpanded) FitIcons.ChevronUp else FitIcons.ChevronRight,
                    contentDescription = null,
                    tint = FitThemeTokens.colors.emeraldAccent,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun DayRow(day: StatisticsDayUi) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        Text(
            text = day.title,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = day.caloriesLabel,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            color = toneColor(day.tone),
        )
        Text(
            text = day.spentLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
