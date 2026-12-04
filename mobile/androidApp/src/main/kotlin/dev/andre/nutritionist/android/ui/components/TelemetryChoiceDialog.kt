package dev.andre.nutritionist.android.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.andre.nutritionist.android.R

/** Вопрос об отправке статистики и отчётов о сбоях при первом запуске. Закрыть его без ответа нельзя. */
@Composable
fun TelemetryChoiceDialog(onChosen: (isAllowed: Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.telemetry_choice_title)) },
        text = { Text(stringResource(R.string.telemetry_choice_text)) },
        confirmButton = {
            TextButton(onClick = { onChosen(true) }, modifier = Modifier.testTag("telemetry_allow")) {
                Text(stringResource(R.string.telemetry_choice_allow))
            }
        },
        dismissButton = {
            TextButton(onClick = { onChosen(false) }, modifier = Modifier.testTag("telemetry_decline")) {
                Text(stringResource(R.string.telemetry_choice_decline))
            }
        },
    )
}
