package dev.andre.nutritionist.android.ui.screens.statistics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.statistics.ExpensesUi
import dev.andre.nutritionist.presentation.statistics.MacroKind
import dev.andre.nutritionist.presentation.statistics.MacrosUi
import dev.andre.nutritionist.presentation.statistics.StatisticsKpiUi
import dev.andre.nutritionist.presentation.statistics.StatisticsTone

/** Тёмная карточка экрана статистики с тонкой «стеклянной» границей. */
@Composable
internal fun StatisticsCard(
    modifier: Modifier = Modifier,
    radius: Dp = Spacing.cardRadius,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(radius),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel2),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
internal fun toneColor(tone: StatisticsTone): Color = when (tone) {
    StatisticsTone.GOOD -> FitThemeTokens.colors.emeraldAccent
    StatisticsTone.WARNING -> FitThemeTokens.colors.activityAccent
    StatisticsTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
internal fun StatisticsKpiCard(
    icon: ImageVector,
    accent: Color,
    caption: String,
    kpi: StatisticsKpiUi,
    modifier: Modifier = Modifier,
) {
    StatisticsCard(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth().padding(Spacing.medium)) {
            IconTile(icon = icon, accent = accent)
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(Spacing.extraSmall),
            ) {
                Text(
                    text = kpi.value,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
                Text(
                    text = kpi.unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
            }
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = FitThemeTokens.colors.glassBorderLevel2,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(toneColor(kpi.tone)))
                Text(
                    text = kpi.statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = toneColor(kpi.tone),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun IconTile(icon: ImageVector, accent: Color) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.15f))
            .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
    }
}

/** Заголовок карточки с подписью «название: значение» и отметкой справа. */
@Composable
internal fun StatisticsCardHeader(
    title: String,
    captionPrefix: String?,
    captionValue: String?,
    captionAccent: Color,
    chip: String?,
    chipColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (captionPrefix != null && captionValue != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.extraSmall)) {
                    Text(
                        text = captionPrefix,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = captionValue,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = captionAccent,
                    )
                }
            }
        }
        if (chip != null) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(chipColor.copy(alpha = 0.1f))
                    .border(1.dp, chipColor.copy(alpha = 0.3f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = chip,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = chipColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun ExpensesCard(expenses: ExpensesUi) {
    val accent = FitThemeTokens.colors.emeraldAccent
    StatisticsCard(modifier = Modifier.testTag("statistics_expenses")) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatisticsCardHeader(
                title = expenses.title,
                captionPrefix = stringResource(R.string.statistics_total),
                captionValue = expenses.totalValue,
                captionAccent = MaterialTheme.colorScheme.onSurface,
                chip = expenses.deltaLabel,
                chipColor = toneColor(expenses.deltaTone),
            )
            val budget = expenses.budget
            if (budget != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = budget.limitLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = budget.balanceLabel,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = toneColor(budget.tone),
                        )
                    }
                    ProgressTrack(fraction = budget.usageFraction, color = toneColor(budget.tone))
                }
            } else {
                Text(
                    text = stringResource(R.string.statistics_no_budget),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = FitThemeTokens.colors.glassBorderLevel2)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                expenses.meals.forEach { meal ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(1.dp, FitThemeTokens.colors.glassBorderLevel1, RoundedCornerShape(14.dp))
                            .padding(vertical = 10.dp, horizontal = Spacing.extraSmall),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = meal.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Text(
                            text = meal.value,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            expenses.unpricedNote?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun ProgressTrack(fraction: Float, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(2.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(color),
        )
    }
}

@Composable
internal fun MacrosCard(
    macros: MacrosUi,
    onToggle: () -> Unit,
) {
    val accent = FitThemeTokens.colors.emeraldAccent
    StatisticsCard(modifier = Modifier.testTag("statistics_macros")) {
        Column(modifier = Modifier.fillMaxWidth().animateContentSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(Spacing.medium),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconTile(icon = FitIcons.Target, accent = accent)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = macros.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = macros.summary,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(
                    modifier = Modifier.size(32.dp).clip(CircleShape).background(accent.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (macros.isExpanded) FitIcons.ChevronUp else FitIcons.ChevronRight,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            AnimatedVisibility(visible = macros.isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = Spacing.medium, end = Spacing.medium, bottom = Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    macros.rows.forEach { row ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = row.title,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    text = row.valueLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            ProgressTrack(fraction = row.progress, color = macroColor(row.kind))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun macroColor(kind: MacroKind): Color = when (kind) {
    MacroKind.PROTEINS -> FitThemeTokens.colors.emeraldAccent
    MacroKind.FATS -> FitThemeTokens.colors.activityAccent
    MacroKind.CARBS -> FitThemeTokens.colors.infoAccent
}
