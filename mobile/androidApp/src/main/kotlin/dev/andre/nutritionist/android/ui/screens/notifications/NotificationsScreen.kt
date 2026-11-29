package dev.andre.nutritionist.android.ui.screens.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitScreenHeader
import dev.andre.nutritionist.android.ui.components.FitSection
import dev.andre.nutritionist.android.ui.components.FitSwitchRow
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.notifications.InviteUiModel
import dev.andre.nutritionist.presentation.notifications.NotificationsEvent
import dev.andre.nutritionist.presentation.notifications.NotificationsUiState
import dev.andre.nutritionist.presentation.notifications.SyncProblemUiModel

@Composable
fun NotificationsScreen(
    state: NotificationsUiState,
    onEvent: (NotificationsEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            FitScreenHeader(title = stringResource(R.string.profile_menu_notifications), onBackClick = onBackClick)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.medium),
                verticalArrangement = Arrangement.spacedBy(Spacing.medium),
            ) {
                Feed(state.content, onEvent)
                FitSection(title = stringResource(R.string.notifications_section_reminders)) {
                    state.reminders.forEach { reminder ->
                        FitSwitchRow(
                            title = reminder.title,
                            subtitle = reminder.timeLabel,
                            checked = reminder.enabled,
                            onCheckedChange = {
                                onEvent(NotificationsEvent.Ui.ReminderToggled(reminder.meal, it))
                            },
                        )
                    }
                }
                FitSection(title = stringResource(R.string.notifications_section_delivery)) {
                    FitSwitchRow(
                        title = stringResource(R.string.notifications_system_alerts),
                        subtitle = stringResource(R.string.notifications_system_alerts_desc),
                        checked = state.systemAlertsEnabled,
                        onCheckedChange = { onEvent(NotificationsEvent.Ui.SystemAlertsToggled(it)) },
                    )
                }
                Spacer(modifier = Modifier.height(Spacing.large))
            }
        }
    }
}

@Composable
private fun Feed(content: NotificationsUiState.Content, onEvent: (NotificationsEvent.Ui) -> Unit) {
    when (content) {
        NotificationsUiState.Content.Loading -> CircularProgressIndicator()
        is NotificationsUiState.Content.Error -> FitSection(title = stringResource(R.string.notifications_section_new)) {
            CardText(content.message)
            OutlinedButton(
                onClick = { onEvent(NotificationsEvent.Ui.Refresh) },
                modifier = Modifier.padding(horizontal = Spacing.medium),
            ) { Text(stringResource(R.string.notifications_retry)) }
        }
        is NotificationsUiState.Content.Success -> FitSection(
            title = stringResource(R.string.notifications_section_new),
        ) {
            content.warning?.let { warning ->
                CardText(warning)
                OutlinedButton(
                    onClick = { onEvent(NotificationsEvent.Ui.Refresh) },
                    modifier = Modifier.padding(horizontal = Spacing.medium),
                ) { Text(stringResource(R.string.notifications_retry)) }
            }
            if (content.invites.isEmpty() && content.syncProblem == null && content.warning == null) {
                CardText(stringResource(R.string.notifications_empty))
            }
            content.invites.forEach { InviteCard(it, onEvent) }
            content.syncProblem?.let { SyncProblemCard(it, onEvent) }
        }
    }
}

@Composable
private fun CardText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(Spacing.medium),
    )
}

@Composable
private fun InviteCard(invite: InviteUiModel, onEvent: (NotificationsEvent.Ui) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        Text(
            text = invite.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = FitThemeTokens.colors.emeraldAccent,
        )
        Text(text = invite.description, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
            Button(
                onClick = { onEvent(NotificationsEvent.Ui.InviteAnswered(invite.linkId, accept = true)) },
                enabled = !invite.isBusy,
            ) { Text(stringResource(R.string.notifications_accept)) }
            OutlinedButton(
                onClick = { onEvent(NotificationsEvent.Ui.InviteAnswered(invite.linkId, accept = false)) },
                enabled = !invite.isBusy,
            ) { Text(stringResource(R.string.notifications_decline)) }
        }
    }
}

@Composable
private fun SyncProblemCard(problem: SyncProblemUiModel, onEvent: (NotificationsEvent.Ui) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        Text(
            text = problem.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = FitThemeTokens.colors.activityAccent,
        )
        Text(text = problem.description, style = MaterialTheme.typography.bodyMedium)
        Button(
            onClick = { onEvent(NotificationsEvent.Ui.RetrySyncClicked) },
            enabled = !problem.isSyncing,
        ) { Text(stringResource(R.string.notifications_sync_now)) }
    }
}
