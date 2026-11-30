package dev.andre.nutritionist.android.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.dialogs.RegionPickerDialog
import dev.andre.nutritionist.presentation.settings.SettingsDialogUiModel
import dev.andre.nutritionist.presentation.settings.SettingsEvent
import dev.andre.nutritionist.presentation.settings.SettingsOptionUiModel

@Composable
fun SettingsDialogs(
    dialog: SettingsDialogUiModel,
    onEvent: (SettingsEvent.Ui) -> Unit,
) {
    val dismiss = { onEvent(SettingsEvent.Ui.DialogDismissed) }
    when (dialog) {
        is SettingsDialogUiModel.RegionChoice -> RegionPickerDialog(
            selectedRegionId = dialog.selectedId,
            regions = dialog.regions,
            onRegionSelected = { onEvent(SettingsEvent.Ui.RegionSelected(it)) },
            onDismiss = dismiss,
        )

        is SettingsDialogUiModel.Units -> OptionsDialog(
            title = stringResource(R.string.settings_units),
            options = listOf(SettingsOptionUiModel(Unit, dialog.label, isSelected = true)),
            onSelect = { dismiss() },
            onDismiss = dismiss,
            note = stringResource(R.string.settings_units_note),
        )

        is SettingsDialogUiModel.Language -> OptionsDialog(
            title = stringResource(R.string.settings_language),
            options = dialog.options,
            onSelect = { onEvent(SettingsEvent.Ui.LanguageSelected(it)) },
            onDismiss = dismiss,
            note = stringResource(R.string.settings_language_note),
        )

        is SettingsDialogUiModel.Theme -> OptionsDialog(
            title = stringResource(R.string.settings_theme),
            options = dialog.options,
            onSelect = { onEvent(SettingsEvent.Ui.ThemeSelected(it)) },
            onDismiss = dismiss,
        )

        is SettingsDialogUiModel.Export -> OptionsDialog(
            title = stringResource(R.string.settings_export),
            options = dialog.options,
            onSelect = { onEvent(SettingsEvent.Ui.ExportPeriodSelected(it)) },
            onDismiss = dismiss,
            note = stringResource(R.string.settings_export_note),
        )

        is SettingsDialogUiModel.Username -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.settings_username)) },
            text = {
                OutlinedTextField(
                    value = dialog.input,
                    onValueChange = { onEvent(SettingsEvent.Ui.UsernameInputChanged(it)) },
                    prefix = { Text("@") },
                    supportingText = { Text(stringResource(R.string.settings_username_rule)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("username_input"),
                )
            },
            confirmButton = {
                TextButton(onClick = { onEvent(SettingsEvent.Ui.UsernameSaveClicked) }) {
                    Text(stringResource(R.string.common_save))
                }
            },
            dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.plans_cancel)) } },
        )

        SettingsDialogUiModel.ClearCache -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.settings_clear_cache)) },
            text = { Text(stringResource(R.string.settings_clear_cache_confirm)) },
            confirmButton = {
                TextButton(onClick = { onEvent(SettingsEvent.Ui.ClearCacheConfirmed) }) {
                    Text(stringResource(R.string.settings_clear_action))
                }
            },
            dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.plans_cancel)) } },
        )
    }
}

@Composable
private fun <T> OptionsDialog(
    title: String,
    options: List<SettingsOptionUiModel<T>>,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    note: String? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.extraSmall)) {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = option.isSelected,
                                role = Role.RadioButton,
                                onClick = { onSelect(option.value) },
                            )
                            .padding(vertical = Spacing.small),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
                    ) {
                        RadioButton(selected = option.isSelected, onClick = null)
                        Text(option.label)
                    }
                }
                if (note != null) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_close)) } },
    )
}
