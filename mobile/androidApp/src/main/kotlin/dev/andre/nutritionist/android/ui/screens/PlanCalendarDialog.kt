package dev.andre.nutritionist.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.dashboard.PlanCalendarDayUiModel
import dev.andre.nutritionist.presentation.dashboard.PlanCalendarUiModel
import kotlinx.datetime.LocalDate

/** Выбор ровно стольких дат, на сколько дней рассчитан план. */
@Composable
internal fun PlanCalendarDialog(
    calendar: PlanCalendarUiModel,
    onDateToggled: (LocalDate) -> Unit,
    onMonthShifted: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String = stringResource(R.string.add_to_diary_confirm),
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(calendar.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(calendar.counterLabel, style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onMonthShifted(-1) }, modifier = Modifier.testTag("plan_month_previous")) {
                        Text("‹")
                    }
                    Text(
                        text = calendar.monthLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onMonthShifted(1) }, modifier = Modifier.testTag("plan_month_next")) {
                        Text("›")
                    }
                }
                Row {
                    stringArrayResource(R.array.week_days_short).forEach { name ->
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                calendar.weeks.forEach { week ->
                    Row {
                        week.forEach { day -> CalendarCell(day, onDateToggled, Modifier.weight(1f)) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = calendar.canConfirm,
                modifier = Modifier.testTag("plan_dates_confirm"),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
private fun CalendarCell(
    day: PlanCalendarDayUiModel,
    onDateToggled: (LocalDate) -> Unit,
    modifier: Modifier,
) {
    val accent = FitThemeTokens.colors.emeraldAccent
    val color = when {
        day.isSelected -> MaterialTheme.colorScheme.surface
        !day.isEnabled || !day.isCurrentMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(CircleShape)
            .background(if (day.isSelected) accent else Color.Transparent)
            .clickable(enabled = day.isEnabled) { onDateToggled(day.date) }
            .semantics { selected = day.isSelected }
            .testTag("plan_date_${day.date}"),
    ) {
        Text(text = day.label, style = MaterialTheme.typography.bodySmall, color = color)
    }
}
