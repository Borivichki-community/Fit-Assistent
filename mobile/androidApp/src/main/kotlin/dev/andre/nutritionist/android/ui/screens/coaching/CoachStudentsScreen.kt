package dev.andre.nutritionist.android.ui.screens.coaching

import dev.andre.nutritionist.android.ui.components.UnreadDot
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.CircleIconButton
import dev.andre.nutritionist.android.ui.components.ErrorContent
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.FitSwitchRow
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.coaching.CoachClientFilter
import dev.andre.nutritionist.presentation.coaching.CoachClientState
import dev.andre.nutritionist.presentation.coaching.CoachStudentLinkUiModel
import dev.andre.nutritionist.presentation.coaching.CoachStudentsEvent
import dev.andre.nutritionist.presentation.coaching.CoachStudentsUiState
import dev.andre.nutritionist.presentation.coaching.FeedbackEditorUiModel

internal val coachAccent: Color
    @Composable get() = if (MaterialTheme.colorScheme.background.luminance() < 0.2f) Color(0xFF00F090)
    else MaterialTheme.colorScheme.primary

internal val coachCardColor: Color
    @Composable get() = if (MaterialTheme.colorScheme.background.luminance() < 0.2f) Color(0xFF1B1B1F)
    else MaterialTheme.colorScheme.surfaceContainer

private val onCoachAccent: Color
    @Composable get() = if (MaterialTheme.colorScheme.background.luminance() < 0.2f) Color(0xFF00391E)
    else MaterialTheme.colorScheme.onPrimary

/** Список клиентов тренера по макету fitapp_coach1. */
@Composable
fun CoachStudentsScreen(
    state: CoachStudentsUiState,
    onEvent: (CoachStudentsEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onNotificationsClick: () -> Unit = {},
    hasUnreadNotifications: Boolean = false,
    /** Свой ID тренера: для QR-кода и плашки «Мой ID». */
    coachUserId: String = "",
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var scanned by remember { androidx.compose.runtime.mutableStateOf<LinkQr.Scanned?>(null) }
    scanned?.let { link ->
        ScannedLinkDialog(
            scanned = link,
            iAmCoach = true,
            onConfirm = { diary ->
                scanned = null
                onEvent(CoachStudentsEvent.Ui.CanViewDiaryChanged(diary))
                onEvent(CoachStudentsEvent.Ui.PersonPicked(link.userId))
            },
            onDismiss = { scanned = null },
        )
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            CoachHeader(onBackClick, onNotificationsClick, hasUnreadNotifications)
            SearchAndAdd(state, onEvent)
            if (coachUserId.isNotBlank()) {
                MyIdPill(
                    userId = coachUserId,
                    isCoach = true,
                    onScanned = { scanned = it },
                    onMessage = { message -> scope.launch { snackbarHostState.showSnackbar(message) } },
                )
            }
            Filters(state, onEvent)
            when (val content = state.content) {
                CoachStudentsUiState.Content.Loading -> LoadingContent(modifier = Modifier.weight(1f))

                is CoachStudentsUiState.Content.Error -> ErrorContent(
                    message = content.message,
                    onRetry = { onEvent(CoachStudentsEvent.Ui.Retry) },
                    modifier = Modifier.weight(1f),
                )

                is CoachStudentsUiState.Content.Success -> LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().testTag("coach_clients"),
                    contentPadding = PaddingValues(bottom = Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(Spacing.small),
                ) {
                    if (state.showInviteForm) {
                        item { InviteCard(state, onEvent) }
                    }
                    if (content.links.isEmpty()) {
                        item {
                            val isUnfiltered = state.searchQuery.isBlank() && state.filter == CoachClientFilter.ALL
                            Text(
                                text = stringResource(
                                    if (isUnfiltered) R.string.coach_students_empty else R.string.coach_workspace_no_matches,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    items(content.links, key = { it.linkId.raw }) { ClientCard(it, onEvent) }
                }
            }
        }
    }
}

@Composable
private fun CoachHeader(
    onBackClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    hasUnread: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        CircleIconButton(
            icon = FitIcons.ChevronLeft,
            contentDescription = stringResource(R.string.common_back),
            onClick = onBackClick,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(modifier = Modifier.size(7.dp), shape = CircleShape, color = coachAccent) {}
                Text(
                    text = stringResource(R.string.coach_workspace_brand),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = coachAccent,
                )
            }
            Text(
                text = stringResource(R.string.coach_clients_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Box {
            CircleIconButton(
                icon = FitIcons.Notifications,
                contentDescription = stringResource(R.string.profile_menu_notifications),
                onClick = onNotificationsClick,
            )
            if (hasUnread) UnreadDot(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp))
        }
    }
}

@Composable
private fun SearchAndAdd(
    state: CoachStudentsUiState,
    onEvent: (CoachStudentsEvent.Ui) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = state.searchQuery,
            onValueChange = { onEvent(CoachStudentsEvent.Ui.SearchChanged(it)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(coachAccent),
            modifier = Modifier.weight(1f).height(48.dp),
            decorationBox = { field ->
                Surface(shape = CircleShape, color = coachCardColor) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(FitIcons.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Box {
                            if (state.searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.coach_workspace_search),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            field()
                        }
                    }
                }
            },
        )
        Button(
            onClick = { onEvent(CoachStudentsEvent.Ui.InviteFormToggled) },
            modifier = Modifier.height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = coachAccent, contentColor = onCoachAccent),
        ) {
            Icon(FitIcons.Coach, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(16.dp))
            Text(stringResource(R.string.coach_workspace_add))
        }
    }
}

@Composable
private fun Filters(
    state: CoachStudentsUiState,
    onEvent: (CoachStudentsEvent.Ui) -> Unit,
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.filters.forEach { item ->
            val selected = state.filter == item.filter
            val label = when (item.filter) {
                CoachClientFilter.ALL -> R.string.coach_filter_all
                CoachClientFilter.NEEDS_ATTENTION -> R.string.coach_filter_attention
            }
            Surface(
                onClick = { onEvent(CoachStudentsEvent.Ui.FilterSelected(item.filter)) },
                color = if (selected) coachAccent else coachCardColor,
                contentColor = if (selected) onCoachAccent else MaterialTheme.colorScheme.onSurface,
                shape = CircleShape,
                modifier = Modifier.testTag("coach_filter_${item.filter.name}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
                    Text("(${item.countLabel})", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun InviteCard(
    state: CoachStudentsUiState,
    onEvent: (CoachStudentsEvent.Ui) -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = coachCardColor), shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.small)) {
            OutlinedTextField(
                value = state.studentIdInput,
                onValueChange = { onEvent(CoachStudentsEvent.Ui.StudentIdChanged(it)) },
                label = { Text(stringResource(R.string.coach_students_invite_placeholder)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium),
            )
            FitSwitchRow(
                title = stringResource(R.string.coach_students_allow_diary),
                subtitle = stringResource(R.string.coach_students_allow_diary_hint),
                checked = state.canViewDiary,
                onCheckedChange = { onEvent(CoachStudentsEvent.Ui.CanViewDiaryChanged(it)) },
            )
            Button(
                onClick = { onEvent(CoachStudentsEvent.Ui.InviteClicked) },
                enabled = !state.isInviting,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium),
            ) {
                Text(stringResource(R.string.coach_students_invite_btn))
            }
            FoundPeople(state.found) { onEvent(CoachStudentsEvent.Ui.PersonPicked(it)) }
        }
    }
}

@Composable
private fun ClientCard(
    client: CoachStudentLinkUiModel,
    onEvent: (CoachStudentsEvent.Ui) -> Unit,
) {
    val tokens = FitThemeTokens.colors
    val openDiary = { onEvent(CoachStudentsEvent.Ui.OpenDiaryClicked(client.studentId)) }
    Card(colors = CardDefaults.cardColors(containerColor = coachCardColor), shape = RoundedCornerShape(22.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (client.canOpenDiary) Modifier.clickable(onClick = openDiary) else Modifier)
                .padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ClientAvatar(photo = client.avatar, isOnline = client.state == CoachClientState.ONLINE)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = client.studentLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = listOfNotNull(client.statusLabel, client.goalLabel).joinToString(" • "),
                        style = MaterialTheme.typography.labelMedium,
                        color = when (client.state) {
                            CoachClientState.ONLINE -> coachAccent
                            CoachClientState.REQUEST,
                            CoachClientState.AWAITING_MENU,
                            -> tokens.sunsetAccent
                            CoachClientState.INVITED,
                            CoachClientState.NO_ACCESS,
                            CoachClientState.OFFLINE,
                            CoachClientState.UNKNOWN,
                            -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                if (client.canAssign && client.feedbackEditor == null) {
                    CircleIconButton(
                        icon = FitIcons.MoreVertical,
                        contentDescription = stringResource(R.string.coach_feedback_write),
                        onClick = { onEvent(CoachStudentsEvent.Ui.OpenFeedback(client.linkId)) },
                    )
                }
                if (client.canOpenDiary) {
                    CircleIconButton(
                        icon = FitIcons.ChevronRight,
                        contentDescription = stringResource(R.string.coach_students_open_diary),
                        onClick = openDiary,
                    )
                }
            }
            client.day?.let { PlanVersusFact(title = stringResource(R.string.coach_client_today), day = it) }
            client.feedback?.let {
                Text(
                    text = stringResource(R.string.coach_feedback_sent, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (client.state) {
                CoachClientState.REQUEST -> RequestActions(client, onEvent)
                CoachClientState.INVITED -> TextButton(
                    onClick = { onEvent(CoachStudentsEvent.Ui.EndLinkClicked(client.linkId)) },
                    enabled = !client.isBusy,
                ) {
                    Text(stringResource(R.string.coach_client_withdraw))
                }
                CoachClientState.AWAITING_MENU -> Button(
                    onClick = { onEvent(CoachStudentsEvent.Ui.AssignMenuClicked(client.studentId)) },
                    colors = ButtonDefaults.buttonColors(containerColor = coachAccent, contentColor = onCoachAccent),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(FitIcons.MealForkKnife, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text(stringResource(R.string.coach_students_assign_menu))
                }
                CoachClientState.NO_ACCESS,
                CoachClientState.OFFLINE,
                CoachClientState.UNKNOWN,
                -> OutlinedButton(
                    onClick = { onEvent(CoachStudentsEvent.Ui.AssignMenuClicked(client.studentId)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.coach_students_assign_menu))
                }
                CoachClientState.ONLINE -> Unit
            }
            if (client.state != CoachClientState.REQUEST && client.state != CoachClientState.INVITED) {
                EndWorkButton(client, onEvent)
            }
            client.feedbackEditor?.let { FeedbackEditor(it, onEvent) }
        }
    }
}

@Composable
private fun RequestActions(
    client: CoachStudentLinkUiModel,
    onEvent: (CoachStudentsEvent.Ui) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Button(
            onClick = { onEvent(CoachStudentsEvent.Ui.AnswerRequestClicked(client.linkId, accept = true)) },
            enabled = !client.isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = coachAccent, contentColor = onCoachAccent),
            modifier = Modifier.weight(1f),
        ) {
            Text(stringResource(R.string.student_coaching_accept))
        }
        OutlinedButton(
            onClick = { onEvent(CoachStudentsEvent.Ui.AnswerRequestClicked(client.linkId, accept = false)) },
            enabled = !client.isBusy,
            modifier = Modifier.weight(1f),
        ) {
            Text(stringResource(R.string.student_coaching_decline))
        }
    }
}

@Composable
private fun FeedbackEditor(
    editor: FeedbackEditorUiModel,
    onEvent: (CoachStudentsEvent.Ui) -> Unit,
) {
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

/** Прекращение работы с клиентом: сначала подтверждение, потом связь расторгается. */
@Composable
private fun EndWorkButton(client: CoachStudentLinkUiModel, onEvent: (CoachStudentsEvent.Ui) -> Unit) {
    var isAsked by remember { mutableStateOf(false) }
    TextButton(
        onClick = { isAsked = true },
        enabled = !client.isBusy,
        modifier = Modifier.testTag("coach_end_${client.linkId.raw}"),
    ) {
        Text(stringResource(R.string.coach_client_end), color = MaterialTheme.colorScheme.error)
    }
    if (isAsked) {
        AlertDialog(
            onDismissRequest = { isAsked = false },
            title = { Text(stringResource(R.string.coach_client_end_title)) },
            text = { Text(stringResource(R.string.coach_client_end_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        isAsked = false
                        onEvent(CoachStudentsEvent.Ui.EndLinkClicked(client.linkId))
                    },
                    modifier = Modifier.testTag("coach_end_confirm"),
                ) { Text(stringResource(R.string.coach_client_end), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { isAsked = false }) { Text(stringResource(R.string.coach_feedback_cancel)) }
            },
        )
    }
}
