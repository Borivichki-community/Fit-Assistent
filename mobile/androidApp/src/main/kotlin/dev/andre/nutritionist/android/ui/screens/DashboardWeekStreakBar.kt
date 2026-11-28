package dev.andre.nutritionist.android.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import dev.andre.nutritionist.presentation.model.CalendarMonthDayUiModel
import dev.andre.nutritionist.presentation.model.DayOfWeekUiModel
import kotlinx.datetime.LocalDate
import kotlin.time.Clock

private val WEEKDAY_HEADERS = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

/**
 * Карточка календаря дневника в стиле fitapp_1:
 * по умолчанию показывает 7 дней недели, а при нажатии на название месяца разворачивается в сетку месяца.
 */
@Composable
fun DashboardWeekStreakBar(
    monthYearLabel: String,
    weekNumberLabel: String,
    weekDays: List<DayOfWeekUiModel>,
    onDaySelected: (Long) -> Unit,
    onPreviousWeekClick: () -> Unit,
    onNextWeekClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedDateEpochMs: Long = 0L,
    loggedDates: Set<LocalDate> = emptySet(),
) {
    val extendedColors = FitThemeTokens.colors
    val shadowElevation = if (extendedColors.isDark) 0.dp else 2.dp
    val effectiveSelectedMs = if (selectedDateEpochMs > 0L) {
        selectedDateEpochMs
    } else {
        weekDays.firstOrNull { it.isSelected }?.dateEpochMs ?: Clock.System.now().toEpochMilliseconds()
    }
    var isMonthExpanded by rememberSaveable { mutableStateOf(false) }
    var displayedMonthAnchorMs by remember(effectiveSelectedMs) {
        mutableLongStateOf(effectiveSelectedMs)
    }

    val headerMonthLabel = if (isMonthExpanded) {
        DateFormatter.formatMonthYear(displayedMonthAnchorMs)
    } else {
        monthYearLabel
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
        shadowElevation = shadowElevation,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            displayedMonthAnchorMs = effectiveSelectedMs
                            isMonthExpanded = !isMonthExpanded
                        }
                        .padding(vertical = 2.dp)
                        .testTag("calendar_expand_toggle"),
                ) {
                    Text(
                        text = headerMonthLabel,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    Icon(
                        imageVector = if (isMonthExpanded) FitIcons.ChevronUp else FitIcons.ChevronDown,
                        contentDescription = stringResource(
                            if (isMonthExpanded) R.string.diary_collapse_calendar else R.string.diary_expand_calendar,
                        ),
                        tint = extendedColors.emeraldAccent,
                        modifier = Modifier.size(16.dp),
                    )

                    if (!isMonthExpanded && weekNumberLabel.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = extendedColors.emeraldAccent.copy(alpha = 0.12f),
                        ) {
                            Text(
                                text = weekNumberLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    letterSpacing = 0.6.sp,
                                ),
                                color = extendedColors.emeraldAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WeekArrowButton(
                        icon = FitIcons.ChevronLeft,
                        contentDescription = stringResource(
                            if (isMonthExpanded) R.string.diary_prev_month else R.string.diary_prev_week,
                        ),
                        onClick = {
                            if (isMonthExpanded) {
                                displayedMonthAnchorMs = DateFormatter.shiftMonthsEpochMs(displayedMonthAnchorMs, -1)
                            } else {
                                onPreviousWeekClick()
                            }
                        },
                        modifier = Modifier.testTag("calendar_prev_week"),
                    )
                    WeekArrowButton(
                        icon = FitIcons.ChevronRight,
                        contentDescription = stringResource(
                            if (isMonthExpanded) R.string.diary_next_month else R.string.diary_next_week,
                        ),
                        onClick = {
                            if (isMonthExpanded) {
                                displayedMonthAnchorMs = DateFormatter.shiftMonthsEpochMs(displayedMonthAnchorMs, 1)
                            } else {
                                onNextWeekClick()
                            }
                        },
                        modifier = Modifier.testTag("calendar_next_week"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            AnimatedVisibility(visible = !isMonthExpanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    weekDays.forEach { day ->
                        DayPillItem(
                            day = day,
                            onClick = { onDaySelected(day.dateEpochMs) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("calendar_day_${day.date}"),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isMonthExpanded) {
                val monthCells = remember(displayedMonthAnchorMs, effectiveSelectedMs, loggedDates) {
                    DateFormatter.monthGrid(
                        displayMonthAnchorEpochMs = displayedMonthAnchorMs,
                        selectedDateEpochMs = effectiveSelectedMs,
                        datesWithMeals = loggedDates,
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calendar_month_grid"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        WEEKDAY_HEADERS.forEach { dayName ->
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = dayName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    monthCells.chunked(7).forEach { weekRow ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            weekRow.forEach { cell ->
                                MonthDayCell(
                                    cell = cell,
                                    onClick = {
                                        onDaySelected(cell.dateEpochMs)
                                        isMonthExpanded = false
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("calendar_month_day_${cell.date}"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthDayCell(
    cell: CalendarMonthDayUiModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors
    val containerColor = when {
        cell.isSelected -> MaterialTheme.colorScheme.onSurface
        cell.isToday -> extendedColors.emeraldAccent.copy(alpha = 0.14f)
        else -> Color.Transparent
    }
    val textColor = when {
        cell.isSelected -> MaterialTheme.colorScheme.inverseOnSurface
        !cell.isCurrentMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        cell.isToday -> extendedColors.emeraldAccent
        else -> MaterialTheme.colorScheme.onSurface
    }
    val border = when {
        cell.isSelected -> BorderStroke(1.dp, extendedColors.emeraldAccent.copy(alpha = 0.55f))
        cell.isToday -> BorderStroke(1.dp, extendedColors.emeraldAccent.copy(alpha = 0.4f))
        else -> null
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = border,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = cell.dayNumberLabel,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    fontWeight = if (cell.isSelected || cell.isToday) FontWeight.Bold else FontWeight.Medium,
                ),
                color = textColor,
                maxLines = 1,
            )
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(
                        if (cell.hasLoggedMeals) extendedColors.emeraldAccent else Color.Transparent,
                    ),
            )
        }
    }
}

@Composable
private fun WeekArrowButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
        modifier = modifier.size(28.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun DayPillItem(
    day: DayOfWeekUiModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors
    val containerColor = if (day.isSelected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        Color.Transparent
    }
    val dayNameColor = if (day.isSelected) {
        MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val dayNumberColor = if (day.isSelected) {
        MaterialTheme.colorScheme.inverseOnSurface
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderStroke = if (day.isSelected) {
        BorderStroke(1.dp, extendedColors.emeraldAccent.copy(alpha = 0.45f))
    } else {
        null
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = borderStroke,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = day.dayOfWeekName,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = if (day.isSelected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = dayNameColor,
                maxLines = 1,
            )

            Text(
                text = day.dayOfMonth,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    fontWeight = if (day.isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                ),
                color = dayNumberColor,
                maxLines = 1,
            )

            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(
                        if (day.hasLoggedMeals) extendedColors.emeraldAccent else Color.Transparent,
                    ),
            )
        }
    }
}
