package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import dev.andre.nutritionist.presentation.coaching.CoachClientFilter
import dev.andre.nutritionist.presentation.coaching.CoachClientNutritionUiModel

internal val coachAccent: Color
    @Composable get() = if (MaterialTheme.colorScheme.background.luminance() < 0.2f) Color(0xFF00F090)
    else MaterialTheme.colorScheme.primary

internal val coachCardColor: Color
    @Composable get() = if (MaterialTheme.colorScheme.background.luminance() < 0.2f) Color(0xFF1B1B1F)
    else MaterialTheme.colorScheme.surfaceContainer

@Composable
fun CoachStudentsScreen(
    state: CoachStudentsUiState,
    onEvent: (CoachStudentsEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    showMealPlansShortcut: Boolean = true,
    onNotificationsClick: (() -> Unit)? = null,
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
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(modifier = Modifier.size(7.dp), shape = CircleShape, color = coachAccent) {}
                            Text(
                                text = stringResource(R.string.coach_workspace_brand),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = coachAccent,
                            )
                        }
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
                } else if (onNotificationsClick != null) {
                    CircleIconButton(
                        icon = FitIcons.Notifications,
                        contentDescription = stringResource(R.string.profile_menu_notifications),
                        onClick = onNotificationsClick,
                    )
                }
            }

            if (!showMealPlansShortcut) {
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
                                    if (state.searchQuery.isBlank()) {
                                        androidx.compose.foundation.layout.Box {
                                            Text(stringResource(R.string.coach_workspace_search), style = MaterialTheme.typography.bodyMedium)
                                            field()
                                        }
                                    } else {
                                        field()
                                    }
                                }
                            }
                        },
                    )
                    Button(
                        onClick = { onEvent(CoachStudentsEvent.Ui.InviteFormToggled) },
                        modifier = Modifier.height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = coachAccent, contentColor = Color(0xFF00391E)),
                    ) {
                        Icon(FitIcons.Coach, contentDescription = null, modifier = Modifier.size(16.dp).padding(end = 3.dp))
                        Text(stringResource(R.string.coach_workspace_add))
                    }
                }
                CoachClientFilters(state, onEvent)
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
                                if (state.searchQuery.isBlank() && state.filter == CoachClientFilter.ALL) R.string.coach_students_empty
                                else R.string.coach_workspace_no_matches,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        CoachClientList(
                            content.links,
                            onEvent,
                            modifier = Modifier.weight(1f),
                            compact = !showMealPlansShortcut,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoachClientFilters(state: CoachStudentsUiState, onEvent: (CoachStudentsEvent.Ui) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.filters.forEach { item ->
            val selected = state.filter == item.filter
            val label = when (item.filter) {
                CoachClientFilter.ALL -> R.string.coach_filter_all
                CoachClientFilter.NEEDS_ATTENTION -> R.string.coach_filter_attention
                CoachClientFilter.ACTIVE -> R.string.coach_filter_active
            }
            Surface(
                onClick = { onEvent(CoachStudentsEvent.Ui.FilterSelected(item.filter)) },
                color = if (selected) coachAccent else coachCardColor,
                contentColor = if (selected) Color(0xFF00391E) else MaterialTheme.colorScheme.onSurface,
                shape = CircleShape,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
                    Text(item.countLabel, style = MaterialTheme.typography.labelSmall)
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
    compact: Boolean,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        items(links, key = { it.linkId.raw }) { client ->
            Card(
                colors = CardDefaults.cardColors(containerColor = coachCardColor),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(Spacing.small),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Icon(FitIcons.Profile, null, Modifier.padding(11.dp), tint = coachAccent)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                client.studentLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val status = when (client.status) {
                                CoachLinkStatus.ACTIVE -> R.string.coach_filter_active
                                CoachLinkStatus.PENDING -> R.string.coach_client_pending
                                CoachLinkStatus.REVOKED -> R.string.coach_client_revoked
                                CoachLinkStatus.UNSPECIFIED -> R.string.coach_client_unavailable
                            }
                            Text(
                                stringResource(status),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (client.status == CoachLinkStatus.ACTIVE) coachAccent
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (compact && client.status == CoachLinkStatus.ACTIVE && client.feedbackEditor == null) {
                            CircleIconButton(
                                icon = FitIcons.MoreVertical,
                                contentDescription = stringResource(R.string.coach_feedback_write),
                                onClick = { onEvent(CoachStudentsEvent.Ui.OpenFeedback(client.linkId)) },
                            )
                        }
                        if (compact && client.canOpenDiary) {
                            CircleIconButton(
                                icon = FitIcons.ChevronRight,
                                contentDescription = stringResource(R.string.coach_students_open_diary),
                                onClick = { onEvent(CoachStudentsEvent.Ui.OpenDiaryClicked(client.studentId)) },
                            )
                        }
                    }
                    client.nutrition?.let { CoachClientNutrition(it) }
                    client.feedback?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    if (compact) {
                        if (!client.canOpenDiary || client.nutrition?.hasEntries == false) {
                            Button(
                                onClick = { onEvent(CoachStudentsEvent.Ui.AssignMenuClicked(client.studentId)) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = coachAccent,
                                    contentColor = Color(0xFF00391E),
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.coach_students_assign_menu))
                            }
                        }
                    } else {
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
                    }
                    val editor = client.feedbackEditor
                    if (editor != null) {
                        CoachFeedbackEditor(editor, onEvent)
                    } else if (!compact && client.status == CoachLinkStatus.ACTIVE) {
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
internal fun CoachClientNutrition(nutrition: CoachClientNutritionUiModel) {
    Text(
        stringResource(R.string.coach_client_today),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        CoachMetric(R.string.detail_calories_title, nutrition.calories, Modifier.weight(1f), highlighted = true)
        CoachMetric(R.string.detail_proteins_title, nutrition.proteins, Modifier.weight(1f))
        CoachMetric(R.string.detail_fats_title, nutrition.fats, Modifier.weight(1f))
        CoachMetric(R.string.detail_carbs_title, nutrition.carbs, Modifier.weight(1f))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            stringResource(if (nutrition.hasEntries) R.string.coach_client_logged else R.string.coach_client_not_logged),
            style = MaterialTheme.typography.labelSmall,
            color = if (nutrition.hasEntries) coachAccent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        nutrition.costLabel?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
    }
}

@Composable
private fun CoachMetric(label: Int, value: String, modifier: Modifier, highlighted: Boolean = false) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = if (highlighted) coachAccent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                color = if (highlighted) coachAccent else MaterialTheme.colorScheme.onSurface,
            )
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
