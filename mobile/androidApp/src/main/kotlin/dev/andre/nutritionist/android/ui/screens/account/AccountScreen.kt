package dev.andre.nutritionist.android.ui.screens.account

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import dev.andre.nutritionist.domain.model.UserRole
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.FitScreenHeader
import dev.andre.nutritionist.android.ui.components.FitSection
import dev.andre.nutritionist.android.ui.components.FitSwitchRow
import dev.andre.nutritionist.android.ui.screens.SettingsActionRow
import dev.andre.nutritionist.presentation.settings.VisibilityUiModel
import dev.andre.nutritionist.android.auth.AuthConfig
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.presentation.account.AccountEvent
import dev.andre.nutritionist.presentation.account.AccountNews
import dev.andre.nutritionist.presentation.account.AccountUiState
import dev.andre.nutritionist.presentation.account.AccountViewModel
import kotlinx.coroutines.launch
import dev.andre.nutritionist.android.ui.openLink
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
fun AccountRoute(
    onBackClick: () -> Unit,
    onEditSurvey: () -> Unit = {},
    currentRole: UserRole? = null,
    onRoleChange: (UserRole) -> Unit = {},
    authConfig: AuthConfig = koinInject(),
    viewModel: AccountViewModel = koinViewModel(),
) {
    val context = LocalContext.current
    val noBrowserMessage = stringResource(R.string.link_open_failed)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.dispatch(AccountEvent.Ui.Opened) }
    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                AccountNews.Leave -> onBackClick()
                // Показ сообщения не задерживает следующий уход с экрана.
                is AccountNews.ShowMessage -> launch { snackbar.showSnackbar(news.message) }
            }
        }
    }
    BackHandler { viewModel.dispatch(AccountEvent.Ui.BackRequested) }
    AccountScreen(
        state = state,
        onEvent = viewModel::dispatch,
        onEditSurvey = onEditSurvey,
        currentRole = currentRole,
        onRoleChange = onRoleChange,
        onManageSessionsClick = {
            if (!context.openLink(authConfig.securityConsoleUri())) {
                scope.launch { snackbar.showSnackbar(noBrowserMessage) }
            }
        },
        snackbar = snackbar,
    )
}

/** Имя и фамилия редактируются и сохраняются при уходе; имя пользователя и почту поменять нельзя. */
@Composable
fun AccountScreen(
    state: AccountUiState,
    onEvent: (AccountEvent.Ui) -> Unit,
    onEditSurvey: () -> Unit = {},
    currentRole: UserRole? = null,
    onRoleChange: (UserRole) -> Unit = {},
    onManageSessionsClick: () -> Unit = {},
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            FitScreenHeader(
                title = stringResource(R.string.account_title),
                onBackClick = { onEvent(AccountEvent.Ui.BackRequested) },
            )
            if (state.isSaving) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.medium),
                verticalArrangement = Arrangement.spacedBy(Spacing.medium),
            ) {
                if (state.isLoading) CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!state.isLoading && state.errorMessage == null) {
                    OutlinedTextField(
                        value = state.firstName,
                        onValueChange = { onEvent(AccountEvent.Ui.FirstNameChanged(it)) },
                        label = { Text(stringResource(R.string.account_first_name)) },
                        singleLine = true,
                        enabled = !state.isSaving,
                        modifier = Modifier.fillMaxWidth().testTag("account_first_name"),
                    )
                    OutlinedTextField(
                        value = state.lastName,
                        onValueChange = { onEvent(AccountEvent.Ui.LastNameChanged(it)) },
                        label = { Text(stringResource(R.string.account_last_name)) },
                        singleLine = true,
                        enabled = !state.isSaving,
                        modifier = Modifier.fillMaxWidth().testTag("account_last_name"),
                    )
                    OutlinedTextField(
                        value = state.username,
                        onValueChange = {},
                        label = { Text(stringResource(R.string.account_username)) },
                        supportingText = { Text(stringResource(R.string.account_read_only)) },
                        enabled = false,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("account_username"),
                    )
                    OutlinedTextField(
                        value = state.email,
                        onValueChange = {},
                        label = { Text(stringResource(R.string.account_email)) },
                        supportingText = { Text(stringResource(R.string.account_read_only)) },
                        enabled = false,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("account_email"),
                    )
                    Text(
                        stringResource(R.string.account_autosave_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // Роль выбирается здесь: в «Моём прогрессе» и в профиле тренера переключателя больше нет.
                    FitSection(title = stringResource(R.string.account_section_role)) {
                        listOf(UserRole.CLIENT to R.string.role_badge_client, UserRole.COACH to R.string.role_badge_coach)
                            .forEach { (role, label) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .selectable(selected = currentRole == role, onClick = { if (currentRole != role) onRoleChange(role) })
                                        .padding(horizontal = Spacing.medium, vertical = Spacing.small)
                                        .testTag("account_role_${role.name}"),
                                ) {
                                    RadioButton(selected = currentRole == role, onClick = null)
                                    Text(stringResource(label), modifier = Modifier.padding(start = Spacing.small))
                                }
                            }
                    }
                    FitSection(title = stringResource(R.string.account_section_body)) {
                        SettingsActionRow(
                            icon = FitIcons.Document,
                            title = stringResource(R.string.settings_survey),
                            subtitle = stringResource(R.string.account_survey_desc),
                            onClick = onEditSurvey,
                        )
                    }
                    FitSection(title = stringResource(R.string.account_section_visibility)) {
                        when (val visibility = state.visibility) {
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
                                onClick = { onEvent(AccountEvent.Ui.RetryVisibility) },
                            )
                            is VisibilityUiModel.Loaded -> FitSwitchRow(
                                title = stringResource(R.string.settings_profile_open),
                                subtitle = stringResource(
                                    if (visibility.isOpen) {
                                        R.string.settings_profile_open_on
                                    } else {
                                        R.string.settings_profile_open_off
                                    },
                                    visibility.followersLabel,
                                ),
                                checked = visibility.isOpen,
                                enabled = !state.isVisibilityBusy,
                                onCheckedChange = { onEvent(AccountEvent.Ui.ProfileOpenChanged(it)) },
                                modifier = Modifier.testTag("account_profile_open"),
                            )
                        }
                    }
                    FitSection(title = stringResource(R.string.account_section_security)) {
                        SettingsActionRow(
                            icon = FitIcons.Key,
                            title = stringResource(R.string.settings_sessions),
                            subtitle = stringResource(R.string.settings_sessions_desc),
                            onClick = onManageSessionsClick,
                        )
                    }
                }
            }
        }
    }
}
