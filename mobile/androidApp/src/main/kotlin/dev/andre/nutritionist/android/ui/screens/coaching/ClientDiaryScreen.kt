package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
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
import dev.andre.nutritionist.android.ui.screens.DashboardWeekStreakBar
import dev.andre.nutritionist.android.ui.screens.MealItemRow
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.presentation.coaching.ClientAssignmentUi
import dev.andre.nutritionist.presentation.coaching.ClientDiaryEvent
import dev.andre.nutritionist.presentation.coaching.ClientDiaryUiState
import dev.andre.nutritionist.presentation.coaching.TargetField
import dev.andre.nutritionist.presentation.coaching.TargetsEditorUi
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import dev.andre.nutritionist.presentation.coaching.ClientMealSlotUi

/** Дневник клиента у тренера по макету fitapp_coach. */
@Composable
fun ClientDiaryScreen(
    state: ClientDiaryUiState,
    onEvent: (ClientDiaryEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    /** Замеры клиента под приёмами пищи; у них своё состояние. */
    progress: @Composable () -> Unit = {},
    /** Потянули вниз: дневник, замеры и фото клиента перечитываются. */
    onRefresh: () -> Unit = { onEvent(ClientDiaryEvent.Ui.Refresh) },
    onOpenAnalytics: () -> Unit = {},
) {
    val success = state.content as? ClientDiaryUiState.Content.Success
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = { if (success != null) ApproveBar(success.canApprove, onEvent) },
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            ClientHeader(state, success?.goalLabel, onBackClick, onEvent)
            when (val content = state.content) {
                ClientDiaryUiState.Content.Loading -> LoadingContent(modifier = Modifier.weight(1f))

                is ClientDiaryUiState.Content.Error -> ErrorContent(
                    message = content.message,
                    onRetry = { onEvent(ClientDiaryEvent.Ui.Retry) },
                    modifier = Modifier.weight(1f),
                )

                is ClientDiaryUiState.Content.Success -> {
                    // Индикатор — короткий отклик на жест: данные приходят сами и заменяют показанные.
                    var isRefreshing by remember { mutableStateOf(false) }
                    LaunchedEffect(isRefreshing) {
                        if (isRefreshing) {
                            kotlinx.coroutines.delay(REFRESH_INDICATOR_MS)
                            isRefreshing = false
                        }
                    }
                    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = {
                            isRefreshing = true
                            onRefresh()
                        },
                        modifier = Modifier.weight(1f).testTag("client_diary_refresh"),
                    ) {
                        DiaryList(content, state.canEditTargets, onEvent, progress, Modifier.fillMaxSize(), onOpenAnalytics)
                    }
                }
            }
        }
    }
    state.assignSheet?.let { AssignPlanSheet(it, onEvent) }
    state.targetsEditor?.let { TargetsDialog(it, onEvent) }
    state.note?.let { editor ->
        AlertDialog(
            onDismissRequest = { onEvent(ClientDiaryEvent.Ui.CloseNote) },
            title = { Text(stringResource(R.string.coach_feedback_write)) },
            text = {
                OutlinedTextField(
                    value = editor.text,
                    onValueChange = { onEvent(ClientDiaryEvent.Ui.NoteChanged(it)) },
                    enabled = editor.canEdit,
                    label = { Text(stringResource(R.string.coach_feedback_label)) },
                    modifier = Modifier.fillMaxWidth().testTag("client_note_input"),
                )
            },
            confirmButton = {
                TextButton(onClick = { onEvent(ClientDiaryEvent.Ui.SendNote) }, enabled = editor.canSend) {
                    Text(stringResource(R.string.coach_feedback_send))
                }
            },
            dismissButton = {
                TextButton(onClick = { onEvent(ClientDiaryEvent.Ui.CloseNote) }, enabled = editor.canEdit) {
                    Text(stringResource(R.string.coach_feedback_cancel))
                }
            },
        )
    }
}

@Composable
private fun ClientHeader(
    state: ClientDiaryUiState,
    goalLabel: String?,
    onBackClick: () -> Unit,
    onEvent: (ClientDiaryEvent.Ui) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium, vertical = Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        CircleIconButton(
            icon = FitIcons.ChevronLeft,
            contentDescription = stringResource(R.string.common_back),
            onClick = onBackClick,
        )
        ClientAvatar(photo = state.avatar, isOnline = true, size = 44.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = state.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = goalLabel ?: stringResource(R.string.coach_client_diary),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        CircleIconButton(
            icon = FitIcons.Edit,
            contentDescription = stringResource(R.string.coach_feedback_write),
            onClick = { onEvent(ClientDiaryEvent.Ui.OpenNote) },
        )
    }
}

@Composable
private fun DiaryList(
    content: ClientDiaryUiState.Content.Success,
    canEditTargets: Boolean,
    onEvent: (ClientDiaryEvent.Ui) -> Unit,
    progress: @Composable () -> Unit,
    modifier: Modifier,
    onOpenAnalytics: () -> Unit = {},
) {
    // Что показано под планом: питание, тренировка или прогресс клиента.
    var section by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    LazyColumn(
        modifier = modifier.fillMaxWidth().testTag("client_diary_list"),
        contentPadding = PaddingValues(horizontal = Spacing.medium, vertical = Spacing.small),
        verticalArrangement = Arrangement.spacedBy(Spacing.medium),
    ) {
        item {
            DashboardWeekStreakBar(
                monthYearLabel = content.monthLabel,
                weekNumberLabel = content.weekLabel,
                weekDays = content.weekDays,
                selectedDateEpochMs = content.selectedDateEpochMs,
                loggedDates = content.loggedDates,
                onDaySelected = { onEvent(ClientDiaryEvent.Ui.DateSelected(it)) },
                onPreviousWeekClick = { onEvent(ClientDiaryEvent.Ui.PreviousWeek) },
                onNextWeekClick = { onEvent(ClientDiaryEvent.Ui.NextWeek) },
            )
        }
        item { PlanCard(content, canEditTargets, onEvent) }
        val notice = content.diaryNotice
        if (notice != null) {
            item {
                Text(notice, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (content.day == null && notice == null) {
            item { LoadingContent(modifier = Modifier.fillMaxWidth().height(120.dp)) }
        }
        item("client_sections") {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small), modifier = Modifier.fillMaxWidth().testTag("client_sections")) {
                    listOf(R.string.client_section_food, R.string.plan_workout_title, R.string.statistics_progress_title).forEachIndexed { index, label ->
                        dev.andre.nutritionist.android.ui.components.FitChoiceChip(
                            label = stringResource(label),
                            selected = section == index,
                            onClick = { section = index },
                            modifier = Modifier.weight(1f).testTag("client_section_$index"),
                        )
                    }
                }
                OutlinedButton(onClick = onOpenAnalytics, modifier = Modifier.fillMaxWidth().testTag("client_analytics_open")) {
                    Text(stringResource(R.string.client_analytics_open))
                }
            }
        }
        if (section == 0 && content.slots.isNotEmpty()) {
            items(content.slots, key = { it.type.name }) { MealSlot(it, onEvent) }
        }
        if (section == 1) content.workouts?.let { workouts ->
            item("client_workouts") {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.plan_workout_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { onEvent(ClientDiaryEvent.Ui.AddWorkoutClicked) },
                        modifier = Modifier.testTag("client_add_workout"),
                    ) { Text(stringResource(R.string.today_add_exercise)) }
                }
            }
            if (workouts.isEmpty()) {
                item("client_workouts_empty") {
                    Text(stringResource(R.string.coach_client_no_workouts), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(workouts, key = { "workout_${it.id.raw}" }) { workout ->
                dev.andre.nutritionist.android.ui.screens.exercises.ExerciseListCard(
                    item = dev.andre.nutritionist.presentation.exercises.ExerciseItemUi(
                        id = dev.andre.nutritionist.domain.model.ExerciseCardId(workout.id.raw),
                        title = workout.title,
                        subtitle = workout.subtitle,
                        kindLabel = stringResource(R.string.plan_workout_tag),
                        badge = null,
                        likesLabel = null,
                        isFavorite = false,
                        hasPhoto = false,
                    ),
                    onClick = { onEvent(ClientDiaryEvent.Ui.WorkoutClicked(workout.id)) },
                    onFavorite = null,
                )
            }
        }
        if (section == 2) item { progress() }
        if (content.assignments.isNotEmpty()) {
            item { Assignments(content.assignments, onEvent) }
        }
    }
}

@Composable
private fun PlanCard(
    content: ClientDiaryUiState.Content.Success,
    canEditTargets: Boolean,
    onEvent: (ClientDiaryEvent.Ui) -> Unit,
) {
    Surface(shape = RoundedCornerShape(24.dp), color = coachCardColor) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            // Подпись на всю ширину, кнопки под ней: в одной строке с кнопками подпись сжималась в столбик из букв.
            Text(
                text = content.planLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth().testTag("client_plan_label"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onEvent(ClientDiaryEvent.Ui.OpenPlans) },
                    modifier = Modifier.weight(1f).testTag("client_plans"),
                ) { Text(stringResource(R.string.coach_client_plans), maxLines = 1) }
                OutlinedButton(
                    onClick = { onEvent(ClientDiaryEvent.Ui.OpenAssign) },
                    modifier = Modifier.weight(1f).testTag("client_assign"),
                ) { Text(stringResource(R.string.coach_students_assign_menu), maxLines = 1) }
            }
            content.day?.let { PlanVersusFact(title = stringResource(R.string.coach_client_fact_plan), day = it) }
            if (canEditTargets) {
                OutlinedButton(
                    onClick = { onEvent(ClientDiaryEvent.Ui.OpenTargets) },
                    modifier = Modifier.fillMaxWidth().testTag("client_targets_edit"),
                ) { Text(stringResource(R.string.coach_targets_edit)) }
            }
            content.remainingLabel?.let {
                Text(it, style = MaterialTheme.typography.labelLarge, color = FitThemeTokens.colors.sunsetAccent)
            }
            if (content.isDayApproved) {
                Text(
                    text = stringResource(R.string.coach_day_approved),
                    style = MaterialTheme.typography.labelLarge,
                    color = coachAccent,
                    modifier = Modifier.testTag("coach_day_approved"),
                )
            }
            content.dayNote?.let {
                Text(
                    text = stringResource(R.string.coach_day_note, it),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("coach_day_note"),
                )
            }
            content.feedback?.let {
                Text(
                    text = stringResource(R.string.coach_feedback_sent, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MealSlot(
    slot: ClientMealSlotUi,
    onEvent: (ClientDiaryEvent.Ui) -> Unit,
) {
    val tokens = FitThemeTokens.colors
    Surface(shape = RoundedCornerShape(24.dp), color = coachCardColor) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                Icon(slot.type.icon(), contentDescription = null, tint = tokens.sunsetAccent, modifier = Modifier.size(24.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(slot.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(
                        text = slot.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = slot.statusLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (slot.isFilled) tokens.emeraldAccent else tokens.sunsetAccent,
                )
                // Плюс в заголовке, как в дневнике клиента: отдельной кнопки «добавить» под блюдами больше нет.
                Surface(
                    onClick = { onEvent(ClientDiaryEvent.Ui.AddEntryClicked(slot.type)) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, tokens.glassBorderLevel1),
                    modifier = Modifier.size(28.dp).testTag("add_entry_${slot.type.name}"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FitIcons.Plus,
                            contentDescription = stringResource(R.string.client_entry_add),
                            tint = tokens.emeraldAccent,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
            slot.entries.forEach { entry ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                    Box(modifier = Modifier.weight(1f)) {
                        MealItemRow(
                            entry = entry,
                            onClick = { onEvent(ClientDiaryEvent.Ui.EntryClicked(entry.id)) },
                            readOnly = true,
                        )
                    }
                    CircleIconButton(
                        icon = FitIcons.Edit,
                        contentDescription = stringResource(R.string.client_entry_edit),
                        onClick = { onEvent(ClientDiaryEvent.Ui.EditEntryClicked(entry.id)) },
                        modifier = Modifier.testTag("edit_entry_${entry.id.raw}"),
                    )
                }
            }
            if (!slot.isFilled) {
                Text(
                    text = slot.emptyHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Assignments(
    assignments: List<ClientAssignmentUi>,
    onEvent: (ClientDiaryEvent.Ui) -> Unit,
) {
    Surface(shape = RoundedCornerShape(24.dp), color = coachCardColor) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            Text(
                text = stringResource(R.string.coach_client_assignments),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            assignments.forEach { assignment ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(assignment.title, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = assignment.statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (assignment.canCancel) {
                        TextButton(onClick = { onEvent(ClientDiaryEvent.Ui.CancelAssignment(assignment.id)) }) {
                            Text(stringResource(R.string.coach_client_withdraw_plan))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApproveBar(
    canApprove: Boolean,
    onEvent: (ClientDiaryEvent.Ui) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium, vertical = Spacing.small),
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = { onEvent(ClientDiaryEvent.Ui.ApproveDay) },
            enabled = canApprove,
            colors = ButtonDefaults.buttonColors(containerColor = coachAccent),
            modifier = Modifier.weight(1f).height(48.dp),
        ) {
            Icon(FitIcons.CheckCircle, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
            Text(stringResource(R.string.coach_client_approve_day))
        }
    }
}

private fun MealType.icon(): ImageVector = when (this) {
    MealType.BREAKFAST -> FitIcons.Sun
    MealType.LUNCH -> FitIcons.Sun
    MealType.DINNER -> FitIcons.Sunset
    MealType.SNACK -> FitIcons.Bowl
}

/** Нормы клиента: калории и БЖУ в граммах; «Вернуть расчёт» снимает назначение тренера. */
@Composable
private fun TargetsDialog(editor: TargetsEditorUi, onEvent: (ClientDiaryEvent.Ui) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(ClientDiaryEvent.Ui.CloseTargets) },
        title = { Text(stringResource(R.string.coach_targets_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                Text(
                    stringResource(R.string.coach_targets_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TargetField(R.string.coach_targets_calories, editor.calories, editor.canEdit, "client_target_calories") {
                    onEvent(ClientDiaryEvent.Ui.TargetChanged(TargetField.CALORIES, it))
                }
                TargetField(R.string.coach_targets_proteins, editor.proteins, editor.canEdit, "client_target_proteins") {
                    onEvent(ClientDiaryEvent.Ui.TargetChanged(TargetField.PROTEINS, it))
                }
                TargetField(R.string.coach_targets_fats, editor.fats, editor.canEdit, "client_target_fats") {
                    onEvent(ClientDiaryEvent.Ui.TargetChanged(TargetField.FATS, it))
                }
                TargetField(R.string.coach_targets_carbs, editor.carbs, editor.canEdit, "client_target_carbs") {
                    onEvent(ClientDiaryEvent.Ui.TargetChanged(TargetField.CARBS, it))
                }
                editor.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(ClientDiaryEvent.Ui.SaveTargets) },
                enabled = editor.canEdit,
                modifier = Modifier.testTag("client_targets_save"),
            ) { Text(stringResource(R.string.coach_targets_save)) }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = { onEvent(ClientDiaryEvent.Ui.ResetTargets) },
                    enabled = editor.canEdit,
                    modifier = Modifier.testTag("client_targets_reset"),
                ) { Text(stringResource(R.string.coach_targets_reset)) }
                TextButton(onClick = { onEvent(ClientDiaryEvent.Ui.CloseTargets) }, enabled = editor.canEdit) {
                    Text(stringResource(R.string.coach_feedback_cancel))
                }
            }
        },
    )
}

@Composable
private fun TargetField(label: Int, value: String, enabled: Boolean, tag: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

private const val REFRESH_INDICATOR_MS = 900L
