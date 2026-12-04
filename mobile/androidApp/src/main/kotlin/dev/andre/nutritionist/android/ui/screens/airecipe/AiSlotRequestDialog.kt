package dev.andre.nutritionist.android.ui.screens.airecipe

import androidx.compose.ui.res.stringResource
import dev.andre.nutritionist.android.R
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.ui.components.FitChoiceChip
import dev.andre.nutritionist.presentation.airecipe.AiRecipeEvent.Ui
import dev.andre.nutritionist.presentation.airecipe.AiRecipeUiState

/** Пожелания к блюду, которое ИИ подберёт в слот меню. */
@Composable
internal fun AiSlotRequestDialog(sheet: AiRecipeUiState.SlotSheet, onEvent: (Ui) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(Ui.SlotDismissed) },
        title = { Text(sheet.title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                sheet.replaced?.let { Text("Сейчас: $it", style = MaterialTheme.typography.bodySmall) }
                OutlinedTextField(
                    value = sheet.note,
                    onValueChange = { onEvent(Ui.SlotNoteChanged(it)) },
                    label = { Text("Чего хочется?") },
                    placeholder = { Text("Например: рыба без жарки, что-нибудь с творогом") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("ai_slot_note"),
                )
                Text(stringResource(R.string.ai_privacy_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = sheet.calories,
                    onValueChange = { onEvent(Ui.SlotCaloriesChanged(it)) },
                    label = { Text("Калории блюда") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("ai_slot_calories"),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sheet.preferences.forEach { (preference, isSelected) ->
                        FitChoiceChip(
                            label = preference,
                            selected = isSelected,
                            onClick = { onEvent(Ui.SlotPreferenceSelected(preference)) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onEvent(Ui.SlotConfirmed) }, modifier = Modifier.testTag("ai_slot_confirm")) {
                Text("Подобрать")
            }
        },
        dismissButton = { TextButton(onClick = { onEvent(Ui.SlotDismissed) }) { Text("Отмена") } },
    )
}
