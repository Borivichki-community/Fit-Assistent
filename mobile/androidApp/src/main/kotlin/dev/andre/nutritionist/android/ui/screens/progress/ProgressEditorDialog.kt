package dev.andre.nutritionist.android.ui.screens.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.presentation.progress.ProgressEditorUi
import dev.andre.nutritionist.presentation.progress.ProgressEvent

/** Отметка замеров за выбранный день. */
@Composable
internal fun ProgressEditorDialog(editor: ProgressEditorUi, onEvent: (ProgressEvent.Ui) -> Unit) {
    var isPickingDate by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { onEvent(ProgressEvent.Ui.EditorDismissed) },
        title = { Text(stringResource(R.string.progress_editor_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                OutlinedButton(
                    onClick = { isPickingDate = true },
                    enabled = editor.canEdit,
                    modifier = Modifier.fillMaxWidth().testTag("progress_date"),
                ) {
                    Text(stringResource(R.string.progress_date, editor.dayLabel))
                }
                editor.fields.forEach { field ->
                    OutlinedTextField(
                        value = field.value,
                        onValueChange = { onEvent(ProgressEvent.Ui.ValueChanged(field.metric, it)) },
                        enabled = editor.canEdit,
                        label = { Text(field.label) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth().testTag("progress_input_${field.metric.name}"),
                    )
                }
                OutlinedTextField(
                    value = editor.comment,
                    onValueChange = { onEvent(ProgressEvent.Ui.CommentChanged(it)) },
                    enabled = editor.canEdit,
                    label = { Text(stringResource(R.string.progress_comment)) },
                    modifier = Modifier.fillMaxWidth().testTag("progress_comment"),
                )
                editor.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (editor.canDelete) {
                    TextButton(onClick = { onEvent(ProgressEvent.Ui.DeleteClicked) }) {
                        Text(stringResource(R.string.progress_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onEvent(ProgressEvent.Ui.SaveClicked) }, enabled = editor.canEdit) {
                Text(stringResource(R.string.progress_save))
            }
        },
        dismissButton = {
            TextButton(onClick = { onEvent(ProgressEvent.Ui.EditorDismissed) }, enabled = editor.canEdit) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
    if (isPickingDate) {
        ProgressDatePicker(
            editor = editor,
            onPicked = { onEvent(ProgressEvent.Ui.DayPicked(it)) },
            onDismiss = { isPickingDate = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProgressDatePicker(editor: ProgressEditorUi, onPicked: (Long) -> Unit, onDismiss: () -> Unit) {
    val today = editor.todayUtcMillis
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = editor.dayUtcMillis,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= today
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    pickerState.selectedDateMillis?.let(onPicked)
                    onDismiss()
                },
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    ) {
        DatePicker(state = pickerState)
    }
}
