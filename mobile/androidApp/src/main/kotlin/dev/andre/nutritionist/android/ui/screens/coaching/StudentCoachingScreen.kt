package dev.andre.nutritionist.android.ui.screens.coaching

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.clickable
import dev.andre.nutritionist.android.ui.components.FitIcons
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.shape.RoundedCornerShape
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
import dev.andre.nutritionist.domain.model.UserId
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
    /** Планы от тренера: назначенные, подаренные и купленные. */
    onOpenCoachPlans: () -> Unit = {},
    /** Профиль тренера: из заявки или приглашения. */
    onOpenCoach: (UserId) -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            FitScreenHeader(title = stringResource(R.string.coaching_mode_student_title), onBackClick = onBackClick)
            CoachSearchBar(state, onEvent, onOpenDirectory, snackbarHostState)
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
                                content.pendingInvites.forEach { InviteRow(it, onEvent, onOpenCoach) }
                            }
                        }
                    }
                    item {
                        FitSection(title = stringResource(R.string.student_coaching_active_header)) {
                            if (content.activeCoaches.isEmpty()) {
                                Hint(stringResource(R.string.student_coaching_empty_active))
                            }
                            content.activeCoaches.forEach { ActiveCoachRow(it, onEvent, onOpenCoachPlans) }
                        }
                    }
                    if (content.sentRequests.isNotEmpty()) {
                        item {
                            FitSection(title = stringResource(R.string.student_coaching_sent_header)) {
                                content.sentRequests.forEach { SentRequestRow(it, onEvent, onOpenCoach) }
                            }
                        }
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
    onOpenCoach: (UserId) -> Unit,
) {
    CoachPersonHeader(invite) { onOpenCoach(invite.coachId) }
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
    onOpenPlans: () -> Unit,
) {
    // Нажатие на тренера открывает его планы.
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenPlans).testTag("coach_open_plans")) {
        CoachTitle(coach.coachLabel)
        Text(
            stringResource(R.string.student_coaching_coach_plans),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = Spacing.medium),
        )
    }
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
    onOpenCoach: (UserId) -> Unit,
) {
    // Сразу видно, кому заявка; нажатие открывает профиль тренера.
    CoachPersonHeader(request) { onOpenCoach(request.coachId) }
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

/**
 * Поиск тренера — одна строка: открывает всех тренеров с фильтрами по городу и залу.
 * Под ней «Мой ID»: QR, камера для QR тренера, копирование и «Поделиться».
 */
@Composable
private fun CoachSearchBar(
    state: StudentCoachingUiState,
    onEvent: (StudentCoachingEvent.Ui) -> Unit,
    onOpenDirectory: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val scope = rememberCoroutineScope()
    var scanned by remember { androidx.compose.runtime.mutableStateOf<LinkQr.Scanned?>(null) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        androidx.compose.material3.Surface(
            onClick = onOpenDirectory,
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().testTag("open_coach_directory"),
        ) {
            Row(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(FitIcons.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    stringResource(R.string.coach_search_pill),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
        if (state.currentUserId.isNotBlank()) {
            MyIdPill(
                userId = state.currentUserId,
                isCoach = false,
                onScanned = { scanned = it },
                onMessage = { message -> scope.launch { snackbarHostState.showSnackbar(message) } },
            )
        }
        FoundPeople(state.found) { onEvent(StudentCoachingEvent.Ui.PersonPicked(it)) }
    }
    scanned?.let { link ->
        ScannedLinkDialog(
            scanned = link,
            iAmCoach = false,
            onConfirm = { diary ->
                scanned = null
                onEvent(StudentCoachingEvent.Ui.RequestDiaryChanged(diary))
                onEvent(StudentCoachingEvent.Ui.PersonPicked(link.userId))
            },
            onDismiss = { scanned = null },
        )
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

/** Тренер в заявке или приглашении: фото, имя, когда отправлено и статус; вся строка открывает профиль. */
@Composable
private fun CoachPersonHeader(link: StudentCoachInviteUiModel, onClick: () -> Unit) {
    val tokens = dev.andre.nutritionist.android.ui.theme.FitThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.student_coaching_open_coach), onClick = onClick)
            .padding(horizontal = Spacing.medium, vertical = Spacing.small)
            .testTag("coach_link_${link.linkId.raw}"),
        verticalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            dev.andre.nutritionist.android.ui.components.RemotePhoto(
                ref = link.avatar,
                contentDescription = stringResource(R.string.content_avatar),
                modifier = Modifier
                    .size(48.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(tokens.emeraldAccent.copy(alpha = 0.18f)),
            ) {
                Text(
                    text = link.coachName.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = tokens.emeraldAccent,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = link.coachName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                link.dateLabel?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(
                FitIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (link.statusLabel.isNotEmpty()) {
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(50),
                color = tokens.activityAccent.copy(alpha = 0.14f),
            ) {
                Text(
                    text = link.statusLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.activityAccent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}
