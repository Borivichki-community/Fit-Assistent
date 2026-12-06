package dev.andre.nutritionist.android.ui.screens.coaching

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.ErrorContent
import dev.andre.nutritionist.android.ui.components.FitScreenHeader
import dev.andre.nutritionist.android.ui.components.FitSection
import dev.andre.nutritionist.android.ui.components.FitSwitchRow
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.presentation.coaching.StudentCoachInviteUiModel
import dev.andre.nutritionist.presentation.coaching.StudentCoachingEvent
import dev.andre.nutritionist.presentation.coaching.StudentCoachingUiState
import kotlinx.coroutines.launch

/** Тренеры клиента: заявка тренеру, приглашения, свои заявки и действующие связи. */
@Composable
fun StudentCoachingScreen(
    state: StudentCoachingUiState,
    onEvent: (StudentCoachingEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onOpenDirectory: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            FitScreenHeader(title = stringResource(R.string.coaching_mode_student_title), onBackClick = onBackClick)
            OutlinedButton(
                onClick = onOpenDirectory,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.medium)
                    .testTag("open_coach_directory"),
            ) {
                Text(stringResource(R.string.coach_directory_title))
            }
            when (val content = state.content) {
                StudentCoachingUiState.Content.Loading -> LoadingContent(modifier = Modifier.weight(1f))

                is StudentCoachingUiState.Content.Error -> ErrorContent(
                    message = content.message,
                    onRetry = { onEvent(StudentCoachingEvent.Ui.Retry) },
                    modifier = Modifier.weight(1f),
                )

                is StudentCoachingUiState.Content.Success -> LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().testTag("student_coaching_list"),
                    contentPadding = PaddingValues(Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(Spacing.medium),
                ) {
                    if (content.pendingInvites.isNotEmpty()) {
                        item {
                            FitSection(title = stringResource(R.string.student_coaching_pending_header)) {
                                content.pendingInvites.forEach { InviteRow(it, onEvent) }
                            }
                        }
                    }
                    item {
                        FitSection(title = stringResource(R.string.student_coaching_active_header)) {
                            if (content.activeCoaches.isEmpty()) {
                                Hint(stringResource(R.string.student_coaching_empty_active))
                            }
                            content.activeCoaches.forEach { ActiveCoachRow(it, onEvent) }
                        }
                    }
                    if (content.sentRequests.isNotEmpty()) {
                        item {
                            FitSection(title = stringResource(R.string.student_coaching_sent_header)) {
                                content.sentRequests.forEach { SentRequestRow(it, onEvent) }
                            }
                        }
                    }
                    item { RequestSection(state, onEvent) }
                    if (state.currentUserId.isNotBlank()) {
                        item { MyIdSection(state.currentUserId, snackbarHostState) }
                    }
                }
            }
        }
    }
}

@Composable
private fun InviteRow(
    invite: StudentCoachInviteUiModel,
    onEvent: (StudentCoachingEvent.Ui) -> Unit,
) {
    CoachTitle(invite.coachLabel)
    DiarySwitch(invite, onEvent)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium, vertical = Spacing.small),
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        Button(
            onClick = { onEvent(StudentCoachingEvent.Ui.AcceptInviteClicked(invite.linkId)) },
            enabled = !invite.isBusy,
            modifier = Modifier.weight(1f),
        ) {
            Text(stringResource(R.string.student_coaching_accept))
        }
        OutlinedButton(
            onClick = { onEvent(StudentCoachingEvent.Ui.DeclineInviteClicked(invite.linkId)) },
            enabled = !invite.isBusy,
            modifier = Modifier.weight(1f),
        ) {
            Text(stringResource(R.string.student_coaching_decline))
        }
    }
}

@Composable
private fun ActiveCoachRow(
    coach: StudentCoachInviteUiModel,
    onEvent: (StudentCoachingEvent.Ui) -> Unit,
) {
    CoachTitle(coach.coachLabel)
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium)) {
        Text(
            text = stringResource(R.string.coach_feedback_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = coach.feedback ?: stringResource(R.string.coach_feedback_empty),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (coach.dayNotes.isNotEmpty()) {
            Text(
                text = stringResource(R.string.coach_day_notes_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            coach.dayNotes.forEach { Text(text = it, style = MaterialTheme.typography.bodySmall) }
        }
    }
    DiarySwitch(coach, onEvent)
    ProgressSwitch(coach, onEvent)
    OutlinedButton(
        onClick = { onEvent(StudentCoachingEvent.Ui.RevokeCoachClicked(coach.linkId)) },
        enabled = !coach.isBusy,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium, vertical = Spacing.small),
    ) {
        Text(stringResource(R.string.student_coaching_revoke))
    }
}

@Composable
private fun SentRequestRow(
    request: StudentCoachInviteUiModel,
    onEvent: (StudentCoachingEvent.Ui) -> Unit,
) {
    CoachTitle(request.coachLabel)
    Hint(stringResource(R.string.student_coaching_sent_waiting))
    DiarySwitch(request, onEvent)
    OutlinedButton(
        onClick = { onEvent(StudentCoachingEvent.Ui.RevokeCoachClicked(request.linkId)) },
        enabled = !request.isBusy,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium, vertical = Spacing.small),
    ) {
        Text(stringResource(R.string.student_coaching_withdraw))
    }
}

@Composable
private fun DiarySwitch(
    link: StudentCoachInviteUiModel,
    onEvent: (StudentCoachingEvent.Ui) -> Unit,
) {
    FitSwitchRow(
        title = stringResource(R.string.student_coaching_allow_diary_checkbox),
        subtitle = link.diaryAccessLabel,
        checked = link.canViewDiary,
        enabled = !link.isBusy,
        onCheckedChange = { onEvent(StudentCoachingEvent.Ui.DiaryConsentChanged(link.linkId, it)) },
    )
}

@Composable
private fun ProgressSwitch(
    link: StudentCoachInviteUiModel,
    onEvent: (StudentCoachingEvent.Ui) -> Unit,
) {
    FitSwitchRow(
        title = stringResource(R.string.student_coaching_allow_progress_checkbox),
        subtitle = link.progressAccessLabel,
        checked = link.canViewProgress,
        enabled = !link.isBusy,
        onCheckedChange = { onEvent(StudentCoachingEvent.Ui.ProgressConsentChanged(link.linkId, it)) },
        modifier = Modifier.testTag("progress_access_${link.linkId.raw}"),
    )
}

@Composable
private fun RequestSection(
    state: StudentCoachingUiState,
    onEvent: (StudentCoachingEvent.Ui) -> Unit,
) {
    FitSection(title = stringResource(R.string.student_coaching_request_header)) {
        OutlinedTextField(
            value = state.coachIdInput,
            onValueChange = { onEvent(StudentCoachingEvent.Ui.CoachIdChanged(it)) },
            label = { Text(stringResource(R.string.student_coaching_coach_id_label)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.medium, vertical = Spacing.small)
                .testTag("coach_id_input"),
        )
        FitSwitchRow(
            title = stringResource(R.string.student_coaching_allow_diary_checkbox),
            checked = state.requestCanViewDiary,
            onCheckedChange = { onEvent(StudentCoachingEvent.Ui.RequestDiaryChanged(it)) },
        )
        Button(
            onClick = { onEvent(StudentCoachingEvent.Ui.SendRequestClicked) },
            enabled = state.canSendRequest,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium, vertical = Spacing.small),
        ) {
            Text(stringResource(R.string.student_coaching_send_request))
        }
        FoundPeople(state.found) { onEvent(StudentCoachingEvent.Ui.PersonPicked(it)) }
    }
}

@Composable
private fun MyIdSection(
    userId: String,
    snackbarHostState: SnackbarHostState,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val copiedMessage = stringResource(R.string.student_coaching_id_copied)
    FitSection(title = stringResource(R.string.student_coaching_my_id_label)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium, vertical = Spacing.small),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            SelectionContainer(modifier = Modifier.weight(1f)) {
                Text(text = userId, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(
                onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("student_id", userId))
                    coroutineScope.launch { snackbarHostState.showSnackbar(copiedMessage) }
                },
            ) {
                Text(stringResource(R.string.student_coaching_copy_id))
            }
        }
    }
}

@Composable
private fun CoachTitle(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        modifier = Modifier.padding(horizontal = Spacing.medium, vertical = Spacing.small),
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Spacing.medium, vertical = Spacing.extraSmall),
    )
}
