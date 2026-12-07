package dev.andre.nutritionist.android.ui.screens.activity

import android.Manifest
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.health.AndroidHealthConnectGateway
import dev.andre.nutritionist.android.health.PhoneStepCounter
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.activity.ActivityEvent
import dev.andre.nutritionist.presentation.activity.ActivityNews
import dev.andre.nutritionist.presentation.activity.ActivityUiState
import dev.andre.nutritionist.presentation.activity.ActivityViewModel
import dev.andre.nutritionist.presentation.activity.EditorField
import dev.andre.nutritionist.presentation.activity.ExerciseEditorUi
import dev.andre.nutritionist.presentation.activity.HealthUi
import org.koin.androidx.compose.koinViewModel

private const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"

/** Раздел «Упражнения» под приёмами пищи: свои записи, данные Health Connect и инструкция. */
@Composable
fun ActivityRoute(
    dateEpochMs: Long,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ActivityViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        viewModel.dispatch(ActivityEvent.Ui.HealthPermissionAnswered)
    }
    val sensorPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        PhoneStepCounter(context).markAsked()
        viewModel.dispatch(ActivityEvent.Ui.HealthPermissionAnswered)
    }
    LaunchedEffect(dateEpochMs) { viewModel.dispatch(ActivityEvent.Ui.DayChanged(dateEpochMs)) }
    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is ActivityNews.ShowMessage -> onMessage(news.message)
                ActivityNews.RequestHealthPermission -> permissionLauncher.launch(AndroidHealthConnectGateway.PERMISSIONS)
                ActivityNews.RequestStepSensorPermission -> sensorPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                ActivityNews.OpenHealthInstall -> {
                    val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$HEALTH_CONNECT_PACKAGE"))
                    runCatching { context.startActivity(market.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
        }
    }
    ActivitySection(state, viewModel::dispatch, modifier)
}

@Composable
fun ActivitySection(
    state: ActivityUiState,
    onEvent: (ActivityEvent.Ui) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = FitThemeTokens.colors
    Column(modifier = modifier.fillMaxWidth().testTag("activity_section"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.activity_title),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                onClick = { onEvent(ActivityEvent.Ui.AddClicked) },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, tokens.glassBorderLevel1),
                modifier = Modifier.size(28.dp).testTag("activity_add"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(
                        imageVector = FitIcons.Plus,
                        contentDescription = stringResource(R.string.activity_add),
                        tint = tokens.emeraldAccent,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, tokens.glassBorderLevel1),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(Spacing.medium), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                if (state.exercises.isEmpty()) {
                    Text(
                        stringResource(R.string.activity_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.exercises.forEach { exercise ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(exercise.title, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                exercise.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = { onEvent(ActivityEvent.Ui.DeleteClicked(exercise.id)) },
                            modifier = Modifier.testTag("activity_delete_${exercise.id.raw}"),
                        ) { Text(stringResource(R.string.activity_delete)) }
                    }
                }
                if (state.totalLabel.isNotEmpty()) {
                    Text(
                        state.totalLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = tokens.emeraldAccent,
                    )
                }
                HealthBlock(state.health, onEvent)
                TextButton(
                    onClick = { onEvent(ActivityEvent.Ui.InstructionToggled) },
                    modifier = Modifier.testTag("activity_instruction_toggle"),
                ) {
                    Text(stringResource(if (state.isInstructionOpen) R.string.activity_instruction_hide else R.string.activity_instruction_show))
                }
                if (state.isInstructionOpen) {
                    Text(
                        state.instruction,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("activity_instruction"),
                    )
                }
            }
        }
    }
    state.editor?.let { ExerciseDialog(it, onEvent) }
}

@Composable
private fun HealthBlock(health: HealthUi, onEvent: (ActivityEvent.Ui) -> Unit) {
    when (health) {
        HealthUi.Hidden -> Unit
        is HealthUi.Note -> Text(health.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        is HealthUi.Connect -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(health.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(
                onClick = { onEvent(ActivityEvent.Ui.ConnectHealthClicked) },
                modifier = Modifier.fillMaxWidth().testTag("activity_connect_health"),
            ) { Text(health.buttonLabel) }
        }
        is HealthUi.Summary -> Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.testTag("activity_health")) {
            Text(health.stepsLabel, style = MaterialTheme.typography.bodyMedium)
            Text(health.caloriesLabel, style = MaterialTheme.typography.bodyMedium)
            health.workouts.forEach {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ExerciseDialog(editor: ExerciseEditorUi, onEvent: (ActivityEvent.Ui) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(ActivityEvent.Ui.EditorDismissed) },
        title = { Text(stringResource(R.string.activity_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                OutlinedTextField(
                    value = editor.name,
                    onValueChange = { onEvent(ActivityEvent.Ui.FieldChanged(EditorField.NAME, it)) },
                    label = { Text(stringResource(R.string.activity_field_name)) },
                    enabled = editor.canEdit,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("activity_name"),
                )
                OutlinedTextField(
                    value = editor.minutes,
                    onValueChange = { onEvent(ActivityEvent.Ui.FieldChanged(EditorField.MINUTES, it)) },
                    label = { Text(stringResource(R.string.activity_field_minutes)) },
                    enabled = editor.canEdit,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("activity_minutes"),
                )
                OutlinedTextField(
                    value = editor.calories,
                    onValueChange = { onEvent(ActivityEvent.Ui.FieldChanged(EditorField.CALORIES, it)) },
                    label = { Text(stringResource(R.string.activity_field_calories)) },
                    enabled = editor.canEdit,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("activity_calories"),
                )
                editor.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(ActivityEvent.Ui.SaveClicked) },
                enabled = editor.canEdit,
                modifier = Modifier.testTag("activity_save"),
            ) { Text(stringResource(R.string.activity_save)) }
        },
        dismissButton = {
            TextButton(onClick = { onEvent(ActivityEvent.Ui.EditorDismissed) }, enabled = editor.canEdit) {
                Text(stringResource(R.string.coach_feedback_cancel))
            }
        },
    )
}
