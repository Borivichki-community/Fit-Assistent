package dev.andre.nutritionist.android.ui.screens.settings

import androidx.compose.ui.platform.LocalUriHandler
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
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.screens.SettingsActionRow
import dev.andre.nutritionist.presentation.settings.SettingsDialog
import dev.andre.nutritionist.presentation.settings.SettingsEvent
import dev.andre.nutritionist.presentation.settings.SettingsUiState
import dev.andre.nutritionist.presentation.settings.VisibilityUiModel

private const val PRIVACY_URL = "https://fit-assistent.ru/#privacy"

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    onManageSessionsClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onEditName: () -> Unit = {},
    username: String? = null,
    modifier: Modifier = Modifier,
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
                    onManageSessionsClick = onManageSessionsClick,
                    onLogoutClick = onLogoutClick,
                    onEditName = onEditName,
                    username = username,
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
    onManageSessionsClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onEditName: () -> Unit = {},
    username: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(Spacing.medium),
    ) {
        FitSection(title = stringResource(R.string.settings_section_account)) {
            SettingsActionRow(
                icon = FitIcons.Profile,
                title = content.displayName,
                subtitle = content.email,
                onClick = {},
                enabled = false,
                showChevron = false,
            )
            SettingsActionRow(
                icon = FitIcons.Search,
                title = stringResource(R.string.settings_username),
                subtitle = content.username.ifEmpty { stringResource(R.string.settings_username_hint) },
                onClick = {},
                enabled = false,
                showChevron = false,
            )
            when (val visibility = content.visibility) {
                VisibilityUiModel.Loading -> SettingsActionRow(
                    icon = FitIcons.Info,
                    title = stringResource(R.string.settings_profile_open),
                    subtitle = stringResource(R.string.settings_visibility_loading),
                    onClick = {},
                    enabled = false,
                    showChevron = false,
                )
                VisibilityUiModel.Unavailable -> SettingsActionRow(
                    icon = FitIcons.Info,
                    title = stringResource(R.string.settings_profile_open),
                    subtitle = stringResource(R.string.settings_visibility_unavailable),
                    onClick = { onEvent(SettingsEvent.Ui.RetryVisibility) },
                )
                is VisibilityUiModel.Loaded -> FitSwitchRow(
                    title = stringResource(R.string.settings_profile_open),
                    subtitle = stringResource(
                        if (visibility.isOpen) R.string.settings_profile_open_on else R.string.settings_profile_open_off,
                        visibility.followersLabel,
                    ),
                    checked = visibility.isOpen,
                    enabled = !isBusy,
                    onCheckedChange = { onEvent(SettingsEvent.Ui.ProfileOpenChanged(it)) },
                )
            }
            SettingsActionRow(
                icon = FitIcons.Key,
                title = stringResource(R.string.settings_sessions),
                subtitle = stringResource(R.string.settings_sessions_desc),
                onClick = onManageSessionsClick,
            )
            SettingsActionRow(
                icon = FitIcons.Document,
                title = stringResource(R.string.settings_edit_name),
                subtitle = stringResource(R.string.settings_edit_name_desc, username ?: "—"),
                onClick = onEditName,
            )
            SettingsActionRow(
                icon = FitIcons.Logout,
                title = stringResource(R.string.profile_logout_button),
                onClick = onLogoutClick,
                iconTint = MaterialTheme.colorScheme.error,
                textColor = MaterialTheme.colorScheme.error,
                showChevron = false,
            )
        }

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
            val uriHandler = LocalUriHandler.current
            SettingsActionRow(
                icon = FitIcons.Document,
                title = stringResource(R.string.settings_privacy),
                subtitle = stringResource(R.string.settings_privacy_desc),
                onClick = { runCatching { uriHandler.openUri(PRIVACY_URL) } },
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
        Spacer(modifier = Modifier.height(Spacing.large))
    }
}
