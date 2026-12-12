package dev.andre.nutritionist.android.ui.screens.statistics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.statistics.WorkoutBarUi
import dev.andre.nutritionist.presentation.statistics.WorkoutKpiUi
import dev.andre.nutritionist.presentation.statistics.WorkoutPeriod
import dev.andre.nutritionist.presentation.statistics.WorkoutRowUi
import dev.andre.nutritionist.presentation.statistics.WorkoutStatisticsUiState

/** Вкладка «Упражнения» статистики: период, сводка, нагрузка по дням, частые упражнения, мышцы и рекорды. */
internal fun LazyListScope.workoutStatisticsItems(
    state: WorkoutStatisticsUiState,
    onPeriodSelected: (WorkoutPeriod) -> Unit,
) {
    item("workout_periods") {
        StatisticsSegments(
            options = state.periods,
            selected = state.period,
            onSelected = onPeriodSelected,
            accent = FitThemeTokens.colors.activityAccent,
            tagPrefix = "workout_period",
        )
    }
    when (val content = state.content) {
        WorkoutStatisticsUiState.Content.Loading -> item("workout_loading") {
            Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = FitThemeTokens.colors.activityAccent)
            }
        }
        is WorkoutStatisticsUiState.Content.Empty -> item("workout_empty") {
            StatisticsCard {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(Spacing.large),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.small),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(FitThemeTokens.colors.activityAccent.copy(alpha = 0.16f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(FitIcons.Exercise, contentDescription = null, tint = FitThemeTokens.colors.activityAccent) }
                    Text(
                        content.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        is WorkoutStatisticsUiState.Content.Success -> {
            item("workout_kpis") { KpiGrid(content.kpis) }
            item("workout_bars") { StrainBars(content.barsTitle, content.bars) }
            if (content.topExercises.isNotEmpty()) {
                item("workout_top") { RankedList(content.topTitle, content.topExercises, FitThemeTokens.colors.activityAccent, "workout_top") }
            }
            if (content.muscles.isNotEmpty()) {
                item("workout_muscles") { RankedList(content.musclesTitle, content.muscles, FitThemeTokens.colors.planAccent, "workout_muscles") }
            }
            if (content.records.isNotEmpty()) {
                item("workout_records") { RankedList(content.recordsTitle, content.records, FitThemeTokens.colors.sunsetAccent, "workout_records") }
            }
        }
    }
}

@Composable
internal fun KpiGrid(kpis: List<WorkoutKpiUi>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("workout_kpis")) {
        kpis.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { kpi ->
                    StatisticsCard(modifier = Modifier.weight(1f), radius = 18.dp) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                kpi.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                kpi.value,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun StrainBars(title: String, bars: List<WorkoutBarUi>) {
    val tokens = FitThemeTokens.colors
    StatisticsCard(modifier = Modifier.testTag("workout_bars")) {
        Column(modifier = Modifier.padding(Spacing.medium), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Row(
                modifier = Modifier.fillMaxWidth().height(130.dp),
                horizontalArrangement = Arrangement.spacedBy(if (bars.size > 14) 2.dp else 6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                // Подписи у 30 столбиков не помещаются: видна каждая пятая.
                val labelEvery = if (bars.size > 14) 5 else 1
                bars.forEachIndexed { index, bar ->
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        if (bars.size <= 14 && bar.fraction > 0f) {
                            Text(bar.value, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((90 * bar.fraction.coerceAtLeast(0.03f)).dp)
                                .background(
                                    if (bar.fraction > 0f) {
                                        Brush.verticalGradient(listOf(tokens.activityAccent, tokens.sunsetAccent))
                                    } else {
                                        Brush.verticalGradient(listOf(tokens.activityAccent.copy(alpha = 0.15f), tokens.activityAccent.copy(alpha = 0.15f)))
                                    },
                                    RoundedCornerShape(if (bars.size > 14) 3.dp else 6.dp),
                                ),
                        )
                        Text(
                            if (index % labelEvery == 0) bar.label else "",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RankedList(title: String, rows: List<WorkoutRowUi>, accent: Color, tag: String) {
    StatisticsCard(modifier = Modifier.testTag(tag)) {
        Column(modifier = Modifier.padding(Spacing.medium), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            rows.forEach { row ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            row.title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(row.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (row.fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(3.dp)),
                        ) {
                            Box(modifier = Modifier.fillMaxWidth(row.fraction).height(6.dp).background(accent, RoundedCornerShape(3.dp)))
                        }
                    }
                }
            }
        }
    }
}
