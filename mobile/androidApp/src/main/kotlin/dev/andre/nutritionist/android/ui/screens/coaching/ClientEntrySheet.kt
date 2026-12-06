package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.presentation.coaching.ClientEntryEvent
import dev.andre.nutritionist.presentation.coaching.ClientEntryFormUi
import dev.andre.nutritionist.presentation.coaching.EntryField

/** Окно записи клиента: найти блюдо или заполнить вручную. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClientEntrySheet(
    form: ClientEntryFormUi,
    onEvent: (ClientEntryEvent.Ui) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = { onEvent(ClientEntryEvent.Ui.Close) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        ClientEntryContent(form, onEvent)
    }
    if (form.isDeleteAsked) {
        AlertDialog(
            onDismissRequest = { onEvent(ClientEntryEvent.Ui.DeleteDismissed) },
            title = { Text(stringResource(R.string.client_entry_delete_title)) },
            confirmButton = {
                TextButton(onClick = { onEvent(ClientEntryEvent.Ui.DeleteConfirmed) }) {
                    Text(stringResource(R.string.client_entry_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { onEvent(ClientEntryEvent.Ui.DeleteDismissed) }) {
                    Text(stringResource(R.string.coach_feedback_cancel))
                }
            },
        )
    }
}

@Composable
internal fun ClientEntryContent(
    form: ClientEntryFormUi,
    onEvent: (ClientEntryEvent.Ui) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = Spacing.medium, vertical = Spacing.small)
            .testTag("client_entry_sheet"),
        verticalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        Text(form.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            form.mealTypes.forEach { option ->
                FilterChip(
                    selected = option.isSelected,
                    onClick = { onEvent(ClientEntryEvent.Ui.MealTypeSelected(option.type)) },
                    label = { Text(option.label) },
                )
            }
        }
        OutlinedTextField(
            value = form.query,
            onValueChange = { onEvent(ClientEntryEvent.Ui.QueryChanged(it)) },
            label = { Text(stringResource(R.string.client_entry_query)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("client_entry_query"),
        )
        OutlinedButton(
            onClick = { onEvent(ClientEntryEvent.Ui.SearchClicked) },
            enabled = form.canSearch && !form.isSearching,
            modifier = Modifier.fillMaxWidth().testTag("client_entry_search"),
        ) {
            Text(stringResource(if (form.isSearching) R.string.client_entry_searching else R.string.client_entry_search))
        }
        OutlinedButton(
            onClick = { onEvent(ClientEntryEvent.Ui.FavoritesClicked) },
            enabled = !form.isSearching,
            modifier = Modifier.fillMaxWidth().testTag("client_entry_favorites"),
        ) {
            Text(stringResource(R.string.client_entry_favorites))
        }
        OutlinedButton(
            onClick = { onEvent(ClientEntryEvent.Ui.GenerateClicked) },
            enabled = !form.isSearching && form.canGenerate,
            modifier = Modifier.fillMaxWidth().testTag("client_entry_generate"),
        ) {
            Text(stringResource(R.string.client_entry_generate))
        }
        form.searchNotice?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        form.options.forEachIndexed { index, option ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEvent(ClientEntryEvent.Ui.OptionPicked(index)) }
                    .padding(vertical = Spacing.small)
                    .testTag("client_entry_option_$index"),
            ) {
                Text(option.title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    option.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        EntryInput(form, EntryField.NAME, R.string.client_entry_name, onEvent, isNumber = false)
        EntryInput(form, EntryField.WEIGHT, R.string.client_entry_weight, onEvent)
        EntryInput(form, EntryField.CALORIES, R.string.client_entry_calories, onEvent)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
            listOf(
                EntryField.PROTEINS to R.string.client_entry_proteins,
                EntryField.FATS to R.string.client_entry_fats,
                EntryField.CARBS to R.string.client_entry_carbs,
            ).forEach { (field, label) -> EntryInput(form, field, label, onEvent, modifier = Modifier.weight(1f)) }
        }
        form.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = { onEvent(ClientEntryEvent.Ui.SaveClicked) },
            enabled = !form.isSaving,
            modifier = Modifier.fillMaxWidth().testTag("client_entry_save"),
        ) {
            Text(stringResource(if (form.isSaving) R.string.client_entry_saving else R.string.client_entry_save))
        }
        if (form.canDelete) {
            TextButton(
                onClick = { onEvent(ClientEntryEvent.Ui.DeleteClicked) },
                modifier = Modifier.fillMaxWidth().testTag("client_entry_delete"),
            ) { Text(stringResource(R.string.client_entry_delete), color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun EntryInput(
    form: ClientEntryFormUi,
    field: EntryField,
    label: Int,
    onEvent: (ClientEntryEvent.Ui) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    isNumber: Boolean = true,
) {
    OutlinedTextField(
        value = form.fields[field].orEmpty(),
        onValueChange = { onEvent(ClientEntryEvent.Ui.FieldChanged(field, it)) },
        label = { Text(stringResource(label)) },
        enabled = !form.isSaving,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (isNumber) KeyboardType.Decimal else KeyboardType.Text),
        modifier = modifier.testTag("client_entry_${field.name}"),
    )
}
