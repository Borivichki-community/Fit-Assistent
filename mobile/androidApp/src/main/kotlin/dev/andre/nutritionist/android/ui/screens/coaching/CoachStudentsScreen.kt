package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.CircleIconButton
import dev.andre.nutritionist.android.ui.components.ErrorContent
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.presentation.coaching.FeedbackEditorUiModel
import dev.andre.nutritionist.presentation.coaching.CoachStudentsEvent
import dev.andre.nutritionist.presentation.coaching.CoachStudentsUiState
import dev.andre.nutritionist.presentation.coaching.CoachStudentLinkUiModel

@Composable
fun CoachStudentsScreen(
    state: CoachStudentsUiState,
    onEvent: (CoachStudentsEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    showMealPlansShortcut: Boolean = true,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleIconButton(
                        icon = FitIcons.ChevronLeft,
                        contentDescription = stringResource(R.string.common_back),
                        onClick = onBackClick,
                    )
                    Column(modifier = Modifier.padding(start = Spacing.small)) {
                        Text(
                            text = stringResource(R.string.coaching_role_coach),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.coaching_mode_coach_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (showMealPlansShortcut) {
                    OutlinedButton(onClick = { onEvent(CoachStudentsEvent.Ui.OpenMealPlansClicked) }) {
                        Text(
                            text = stringResource(R.string.coaching_mode_plans_title),
                            maxLines = 2,
                        )
                    }
                }
            }

            if (!showMealPlansShortcut) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = { onEvent(CoachStudentsEvent.Ui.SearchChanged(it)) },
                        label = { Text(stringResource(R.string.coach_workspace_search)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.extraLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = { onEvent(CoachStudentsEvent.Ui.InviteFormToggled) }) {
                        Text(stringResource(R.string.coach_workspace_add))
                    }
                }
            }
            if (showMealPlansShortcut || state.showInviteForm) CoachInviteCard(state, onEvent)

            when (val content = state.content) {
                CoachStudentsUiState.Content.Loading -> {
                    LoadingContent(modifier = Modifier.weight(1f))
                }

                is CoachStudentsUiState.Content.Error -> {
                    ErrorContent(
                        message = content.message,
                        onRetry = { onEvent(CoachStudentsEvent.Ui.Retry) },
                        modifier = Modifier.weight(1f),
                    )
                }

                is CoachStudentsUiState.Content.Success -> {
                    if (content.links.isEmpty()) {
                        Text(
                            text = stringResource(
                                if (state.searchQuery.isBlank()) R.string.coach_students_empty
                                else R.string.coach_workspace_no_matches,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        CoachClientList(content.links, onEvent, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CoachInviteCard(state: CoachStudentsUiState, onEvent: (CoachStudentsEvent.Ui) -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            OutlinedTextField(
                value = state.studentIdInput,
                onValueChange = { onEvent(CoachStudentsEvent.Ui.StudentIdChanged(it)) },
                label = { Text(stringResource(R.string.coach_students_invite_placeholder)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = state.canViewDiary,
                    onCheckedChange = { onEvent(CoachStudentsEvent.Ui.CanViewDiaryChanged(it)) },
                )
                Text(
                    text = stringResource(R.string.coach_students_allow_diary),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Button(
                onClick = { onEvent(CoachStudentsEvent.Ui.InviteClicked) },
                enabled = !state.isInviting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.coach_students_invite_btn))
            }
        }
    }
}

@Composable
private fun CoachClientList(
    links: List<CoachStudentLinkUiModel>,
    onEvent: (CoachStudentsEvent.Ui) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        items(links, key = { it.linkId.raw }) { client ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(Spacing.small),
                ) {
                    Text(client.studentLabel, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = client.statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(client.diaryAccessLabel, style = MaterialTheme.typography.bodySmall)
                    client.feedback?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                        if (client.canOpenDiary) {
                            OutlinedButton(
                                onClick = { onEvent(CoachStudentsEvent.Ui.OpenDiaryClicked(client.studentId)) },
                            ) {
                                Text(stringResource(R.string.coach_students_open_diary))
                            }
                        }
                        Button(onClick = { onEvent(CoachStudentsEvent.Ui.AssignMenuClicked(client.studentId)) }) {
                            Text(stringResource(R.string.coach_students_assign_menu))
                        }
                    }
                    val editor = client.feedbackEditor
                    if (editor != null) {
                        CoachFeedbackEditor(editor, onEvent)
                    } else if (client.status == CoachLinkStatus.ACTIVE) {
                        TextButton(onClick = { onEvent(CoachStudentsEvent.Ui.OpenFeedback(client.linkId)) }) {
                            Text(stringResource(R.string.coach_feedback_write))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoachFeedbackEditor(editor: FeedbackEditorUiModel, onEvent: (CoachStudentsEvent.Ui) -> Unit) {
    OutlinedTextField(
        value = editor.text,
        onValueChange = { onEvent(CoachStudentsEvent.Ui.FeedbackChanged(it)) },
        enabled = editor.canEdit,
        label = { Text(stringResource(R.string.coach_feedback_label)) },
        modifier = Modifier.fillMaxWidth(),
    )
    if (editor.showRetry) {
        Text(stringResource(R.string.coach_feedback_retry), color = MaterialTheme.colorScheme.error)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
        TextButton(onClick = { onEvent(CoachStudentsEvent.Ui.CloseFeedback) }, enabled = editor.canEdit) {
            Text(stringResource(R.string.coach_feedback_cancel))
        }
        Button(onClick = { onEvent(CoachStudentsEvent.Ui.SendFeedback) }, enabled = editor.canSend) {
            Text(stringResource(R.string.coach_feedback_send))
        }
    }
}
