package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitChoiceChip
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.screens.PlanCalendarDialog
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.coaching.AssignSheetUi
import dev.andre.nutritionist.presentation.coaching.ClientDiaryEvent

/** Назначение своего рациона клиенту: рацион, дата старта, комментарий и срок доступа. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssignPlanSheet(
    sheet: AssignSheetUi,
    onEvent: (ClientDiaryEvent.Ui) -> Unit,
) {
    var isPickingDate by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = { onEvent(ClientDiaryEvent.Ui.CloseAssign) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.medium, vertical = Spacing.small)
                .testTag("assign_plan_sheet"),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            Text(
                text = stringResource(R.string.coach_students_assign_menu),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            // Сначала вид плана: питание или упражнения.
            PlanKindTabs(sheet.kind, onSelect = { onEvent(ClientDiaryEvent.Ui.AssignKindSelected(it)) })
            if (sheet.plans.isEmpty()) {
                Text(
                    text = stringResource(R.string.coach_assign_no_plans),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { onEvent(ClientDiaryEvent.Ui.OpenPlans) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.coach_client_plans))
                }
            }
            sheet.plans.forEach { plan ->
                Surface(
                    onClick = { onEvent(ClientDiaryEvent.Ui.AssignPlanSelected(plan.id)) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        1.5.dp,
                        if (plan.isSelected) FitThemeTokens.colors.emeraldAccent
                        else FitThemeTokens.colors.glassBorderLevel1,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(Spacing.medium)) {
                        Text(plan.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        Text(
                            text = plan.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                sheet.modes.forEach { mode ->
                    FitChoiceChip(
                        label = mode.label,
                        selected = mode.isSelected,
                        onClick = { onEvent(ClientDiaryEvent.Ui.AssignModeSelected(mode.placeOnDate)) },
                    )
                }
            }
            sheet.modes.firstOrNull { it.isSelected }?.let { mode ->
                Text(
                    text = mode.hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(sheet.startDateLabel, modifier = Modifier.weight(1f))
                TextButton(onClick = { isPickingDate = true }) {
                    Text(stringResource(R.string.assigned_pick_date))
                }
            }
            if (sheet.canPickDates) {
                OutlinedButton(
                    onClick = { onEvent(ClientDiaryEvent.Ui.OpenAssignCalendar) },
                    modifier = Modifier.fillMaxWidth().testTag("assign_pick_days"),
                ) {
                    Text(stringResource(R.string.coach_assign_pick_days))
                }
            }
            OutlinedTextField(
                value = sheet.note,
                onValueChange = { onEvent(ClientDiaryEvent.Ui.AssignNoteChanged(it)) },
                label = { Text(stringResource(R.string.coach_assign_note)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.coach_assign_term), style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                sheet.accessTerms.forEach { term ->
                    FitChoiceChip(
                        label = term.label,
                        selected = term.isSelected,
                        onClick = { onEvent(ClientDiaryEvent.Ui.AssignAccessSelected(term.days)) },
                    )
                }
            }
            Button(
                onClick = { onEvent(ClientDiaryEvent.Ui.SendAssignment) },
                enabled = sheet.canSend,
                modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.medium),
            ) {
                Text(sheet.sendLabel.ifBlank { stringResource(R.string.coach_assign_send) })
            }
        }
    }
    sheet.calendar?.let { calendar ->
        PlanCalendarDialog(
            calendar = calendar,
            onDateToggled = { onEvent(ClientDiaryEvent.Ui.AssignDateToggled(it)) },
            onMonthShifted = { onEvent(ClientDiaryEvent.Ui.AssignMonthShifted(it)) },
            onConfirm = { onEvent(ClientDiaryEvent.Ui.AssignDatesConfirmed) },
            onDismiss = { onEvent(ClientDiaryEvent.Ui.CloseAssignCalendar) },
            confirmLabel = stringResource(R.string.coach_assign_dates_done),
        )
    }
    if (isPickingDate) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = sheet.startDateUtcMillis)
        DatePickerDialog(
            onDismissRequest = { isPickingDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { onEvent(ClientDiaryEvent.Ui.AssignStartPicked(it)) }
                        isPickingDate = false
                    },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { isPickingDate = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
