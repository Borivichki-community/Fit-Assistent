package dev.andre.nutritionist.android.ui.screens.settings

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.FitScreenHeader
import dev.andre.nutritionist.android.ui.components.FitSection
import dev.andre.nutritionist.android.ui.components.FitSwitchRow
import dev.andre.nutritionist.android.ui.components.LegalDocumentsDialog
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.screens.SettingsActionRow
import dev.andre.nutritionist.presentation.settings.SettingsDialog
import dev.andre.nutritionist.presentation.settings.SettingsEvent
import dev.andre.nutritionist.presentation.settings.SettingsUiState

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenBlocked: () -> Unit = {},
    onWriteUs: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            FitScreenHeader(title = stringResource(R.string.profile_menu_settings), onBackClick = onBackClick)
            if (state.isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            when (val content = state.content) {
                SettingsUiState.Content.Loading -> LoadingContent(modifier = Modifier.weight(1f))
                is SettingsUiState.Content.Ready -> SettingsSections(
                    content = content,
                    isBusy = state.isBusy,
                    onEvent = onEvent,
                    onOpenBlocked = onOpenBlocked,
                    onWriteUs = onWriteUs,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    state.dialog?.let { SettingsDialogs(dialog = it, onEvent = onEvent) }
}

@Composable
private fun SettingsSections(
    content: SettingsUiState.Content.Ready,
    isBusy: Boolean,
    onEvent: (SettingsEvent.Ui) -> Unit,
    onOpenBlocked: () -> Unit = {},
    onWriteUs: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(Spacing.medium),
    ) {
        FitSection(title = stringResource(R.string.settings_section_calculation)) {
            SettingsActionRow(
                icon = FitIcons.Wallet,
                title = stringResource(R.string.profile_label_region),
                subtitle = content.regionLabel,
                onClick = { onEvent(SettingsEvent.Ui.DialogRequested(SettingsDialog.REGION)) },
                enabled = !isBusy,
            )
            SettingsActionRow(
                icon = FitIcons.WeightScale,
                title = stringResource(R.string.settings_units),
                subtitle = content.unitsLabel,
                onClick = { onEvent(SettingsEvent.Ui.DialogRequested(SettingsDialog.UNITS)) },
            )
        }

        FitSection(title = stringResource(R.string.settings_section_data)) {
            SettingsActionRow(
                icon = FitIcons.Document,
                title = stringResource(R.string.settings_language),
                subtitle = content.languageLabel,
                onClick = { onEvent(SettingsEvent.Ui.DialogRequested(SettingsDialog.LANGUAGE)) },
            )
            SettingsActionRow(
                icon = FitIcons.Sun,
                title = stringResource(R.string.settings_theme),
                subtitle = content.themeLabel,
                onClick = { onEvent(SettingsEvent.Ui.DialogRequested(SettingsDialog.THEME)) },
            )
            FitSwitchRow(
                title = stringResource(R.string.settings_festive),
                subtitle = stringResource(R.string.settings_festive_desc),
                checked = content.festiveEffects,
                onCheckedChange = { onEvent(SettingsEvent.Ui.FestiveEffectsToggled(it)) },
                modifier = Modifier.testTag("settings_festive"),
            )
            FitSwitchRow(
                title = stringResource(R.string.settings_telemetry),
                subtitle = stringResource(R.string.settings_telemetry_desc),
                checked = content.telemetry,
                onCheckedChange = { onEvent(SettingsEvent.Ui.TelemetryToggled(it)) },
                modifier = Modifier.testTag("settings_telemetry"),
            )
            SettingsActionRow(
                icon = FitIcons.Document,
                title = stringResource(R.string.settings_journal),
                subtitle = stringResource(R.string.settings_journal_desc),
                onClick = { onEvent(SettingsEvent.Ui.ShareJournalClicked) },
            )
            SettingsActionRow(
                icon = FitIcons.Share,
                title = stringResource(R.string.settings_export),
                subtitle = stringResource(R.string.settings_export_desc),
                onClick = { onEvent(SettingsEvent.Ui.DialogRequested(SettingsDialog.EXPORT)) },
                enabled = !isBusy,
            )
            SettingsActionRow(
                icon = FitIcons.Trash,
                title = stringResource(R.string.settings_delete_account),
                subtitle = stringResource(R.string.settings_delete_account_desc),
                onClick = { onEvent(SettingsEvent.Ui.DialogRequested(SettingsDialog.DELETE_ACCOUNT)) },
                enabled = !isBusy,
            )
            SettingsActionRow(
                icon = FitIcons.Trash,
                title = stringResource(R.string.settings_clear_cache),
                subtitle = stringResource(R.string.settings_clear_cache_desc),
                onClick = { onEvent(SettingsEvent.Ui.DialogRequested(SettingsDialog.CLEAR_CACHE)) },
                enabled = !isBusy,
            )
        }
        FitSection(title = stringResource(R.string.settings_section_legal)) {
            var isLegalOpen by remember { mutableStateOf(false) }
            // Единственное место с документами в приложении; при регистрации они открываются из блока согласия.
            SettingsActionRow(
                icon = FitIcons.Document,
                title = stringResource(R.string.settings_section_legal),
                subtitle = stringResource(R.string.settings_legal_desc),
                onClick = { isLegalOpen = true },
            )
            if (isLegalOpen) LegalDocumentsDialog(onDismiss = { isLegalOpen = false })
            SettingsActionRow(
                icon = FitIcons.Profile,
                title = stringResource(R.string.blocked_title),
                subtitle = stringResource(R.string.settings_blocked_desc),
                onClick = onOpenBlocked,
            )
            SettingsActionRow(
                icon = FitIcons.Info,
                title = stringResource(R.string.settings_feedback),
                subtitle = stringResource(R.string.settings_feedback_desc),
                onClick = onWriteUs,
            )
            Text(
                text = stringResource(R.string.medical_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(Spacing.large))
    }
}
