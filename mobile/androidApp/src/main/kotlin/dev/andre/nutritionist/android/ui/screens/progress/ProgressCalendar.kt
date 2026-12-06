package dev.andre.nutritionist.android.ui.screens.progress

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.CircleIconButton
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.progress.ProgressEvent
import dev.andre.nutritionist.presentation.progress.ProgressSelectedDayUi
import dev.andre.nutritionist.presentation.progress.ProgressUiState
import dev.andre.nutritionist.presentation.progress.ProgressWeekDayUi

/** Неделя сверху экрана: выбранный день, отметка дней с замерами и переход на неделю назад или вперёд. */
@Composable
internal fun ProgressWeek(state: ProgressUiState, onEvent: (ProgressEvent.Ui) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small), modifier = Modifier.testTag("progress_week")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            CircleIconButton(
                icon = FitIcons.ChevronLeft,
                contentDescription = stringResource(R.string.progress_week_previous),
                onClick = { onEvent(ProgressEvent.Ui.WeekShifted(-1)) },
                modifier = Modifier.testTag("progress_week_previous"),
            )
            Text(state.monthLabel, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            CircleIconButton(
                icon = FitIcons.ChevronRight,
                contentDescription = stringResource(R.string.progress_week_next),
                onClick = { onEvent(ProgressEvent.Ui.WeekShifted(1)) },
                modifier = Modifier.testTag("progress_week_next"),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            state.week.forEach { day -> WeekDay(day, onEvent, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun WeekDay(day: ProgressWeekDayUi, onEvent: (ProgressEvent.Ui) -> Unit, modifier: Modifier) {
    val tokens = FitThemeTokens.colors
    Surface(
        onClick = { onEvent(ProgressEvent.Ui.DaySelected(day.day)) },
        enabled = !day.isFuture,
        shape = RoundedCornerShape(16.dp),
        color = if (day.isSelected) tokens.emeraldAccent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (day.isSelected) tokens.emeraldAccent else tokens.glassBorderLevel1),
        modifier = modifier.testTag("progress_day_${day.day}"),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                day.weekdayLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                day.numberLabel,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (day.isToday) FontWeight.ExtraBold else FontWeight.Medium,
                ),
                color = if (day.isFuture) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
            )
            Box(modifier = Modifier.size(6.dp)) {
                if (day.hasEntry) Surface(shape = CircleShape, color = tokens.emeraldAccent, modifier = Modifier.size(6.dp)) {}
            }
        }
    }
}

/** Что отмечено за выбранный день и кнопка правки; ниже идут фото и динамика. */
@Composable
internal fun ProgressSelectedDay(day: ProgressSelectedDayUi, onEvent: (ProgressEvent.Ui) -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel1),
        modifier = Modifier.fillMaxWidth().testTag("progress_selected_day"),
    ) {
        Column(modifier = Modifier.padding(Spacing.medium), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
            Text(day.dateLabel, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text(day.valuesLabel, style = MaterialTheme.typography.bodyMedium)
            day.comment?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (day.canEdit) {
                Button(
                    onClick = { onEvent(ProgressEvent.Ui.DayClicked(day.day)) },
                    modifier = Modifier.fillMaxWidth().testTag("progress_add"),
                ) { Text(day.actionLabel) }
            }
        }
    }
}
