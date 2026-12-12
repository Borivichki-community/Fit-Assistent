package dev.andre.nutritionist.android.ui.screens.exercises

import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.AuthorAvatarButton
import dev.andre.nutritionist.android.ui.components.FitChoiceChip
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.RemotePhoto
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.components.rememberAuthorBadge
import dev.andre.nutritionist.android.ui.components.rememberPhotoEditor
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.exercises.ExerciseDetailEvent
import dev.andre.nutritionist.presentation.exercises.ExerciseDetailNews
import dev.andre.nutritionist.presentation.exercises.ExerciseDetailUiState
import dev.andre.nutritionist.presentation.exercises.ExerciseDetailViewModel
import dev.andre.nutritionist.presentation.exercises.ExerciseField
import dev.andre.nutritionist.presentation.exercises.ExerciseFormUi
import dev.andre.nutritionist.presentation.exercises.ExerciseLabels
import dev.andre.nutritionist.presentation.exercises.WorkoutSessionUi
import dev.andre.nutritionist.presentation.publications.AuthorBadgeUiState
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import org.koin.androidx.compose.koinViewModel

@Composable
fun ExerciseDetailRoute(
    exerciseId: ExerciseCardId?,
    day: LocalDate,
    recordId: dev.andre.nutritionist.domain.model.ExerciseRecordId? = null,
    quickAdd: Boolean = false,
    onBackClick: () -> Unit,
    onShare: (CardLink) -> Unit,
    onOpenCard: (ExerciseCardId) -> Unit,
    onOpenAuthor: (UserId) -> Unit = {},
    onLogged: () -> Unit = onBackClick,
    viewModel: ExerciseDetailViewModel = koinViewModel(key = "exercise_${exerciseId?.raw ?: "new"}_${recordId?.raw.orEmpty()}"),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val card = state.content as? ExerciseDetailUiState.Content.Card
    val form = (state.content as? ExerciseDetailUiState.Content.Editing)?.form
    // Новая карточка пишет фото в черновик, своя — в саму карточку; чужой карточке камера не положена.
    val photoTarget = form?.photoTarget ?: card?.photoTarget
    val photoEditor = rememberPhotoEditor(
        target = photoTarget,
        imageId = form?.photo?.id ?: card?.photo?.id,
        onChanged = { viewModel.dispatch(ExerciseDetailEvent.Ui.PhotoChanged(it)) },
        onMessage = { snackbarHostState.showSnackbar(it) },
    )
    val author = rememberAuthorBadge(authorId = card?.foreignAuthorId, onOpenAuthor = onOpenAuthor)
    LaunchedEffect(exerciseId, day, recordId) { viewModel.dispatch(ExerciseDetailEvent.Ui.Load(exerciseId, day, recordId, quickAdd)) }
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                ExerciseDetailNews.Close -> onBackClick()
                // Экран закрывается сразу: снэкбар ждал бы своего исчезновения, поэтому сообщение — короткий тост.
                is ExerciseDetailNews.Logged -> {
                    android.widget.Toast.makeText(context, news.message, android.widget.Toast.LENGTH_SHORT).show()
                    onLogged()
                }
                is ExerciseDetailNews.ShowMessage -> snackbarHostState.showSnackbar(news.message)
                is ExerciseDetailNews.Share -> onShare(news.link)
                is ExerciseDetailNews.OpenCard -> onOpenCard(news.id)
                ExerciseDetailNews.RestFinished -> context.getSystemService(Vibrator::class.java)
                    ?.takeIf { it.hasVibrator() }
                    ?.vibrate(VibrationEffect.createWaveform(REST_END_VIBRATION, -1))
            }
        }
    }
    ExerciseDetailScreen(
        state,
        viewModel::dispatch,
        onBackClick,
        snackbarHostState,
        onPickPhoto = photoEditor.pick.takeIf { photoTarget != null && !photoEditor.isBusy },
        author = author.badge,
        onAuthorClick = author.open,
    )
}

/** Две короткие вибрации: отдых закончился. */
private val REST_END_VIBRATION = longArrayOf(0L, 350L, 150L, 350L)

@Composable
fun ExerciseDetailScreen(
    state: ExerciseDetailUiState,
    onEvent: (ExerciseDetailEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onPickPhoto: (() -> Unit)? = null,
    author: AuthorBadgeUiState.Badge? = null,
    onAuthorClick: () -> Unit = {},
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val content = state.content) {
                ExerciseDetailUiState.Content.Loading -> CircularProgressIndicator(
                    color = FitThemeTokens.colors.activityAccent,
                    modifier = Modifier.align(Alignment.Center),
                )
                is ExerciseDetailUiState.Content.Error -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(Spacing.large),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.medium),
                ) {
                    Text(content.message)
                    OutlinedButton(onClick = onBackClick) { Text(stringResource(R.string.common_back)) }
                }
                is ExerciseDetailUiState.Content.Editing -> ExerciseForm(content.form, content.isBusy, onEvent, onPickPhoto)
                is ExerciseDetailUiState.Content.Card ->
                    ExerciseCardContent(content, onEvent, onBackClick, onPickPhoto, author, onAuthorClick)
            }
        }
    }
    state.planPicker?.let { PlanPickerDialog(it, onEvent) }
}

/** Свои планы (можно несколько) и день, куда встанет упражнение. */
@Composable
private fun PlanPickerDialog(picker: dev.andre.nutritionist.presentation.exercises.PlanPickerUi, onEvent: (ExerciseDetailEvent.Ui) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(ExerciseDetailEvent.Ui.PlanPickerDismissed) },
        title = { Text(stringResource(R.string.exercise_to_plan)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.small), modifier = Modifier.testTag("exercise_plan_picker")) {
                if (picker.isLoading && picker.plans.isEmpty()) CircularProgressIndicator()
                picker.emptyMessage?.let { Text(it) }
                picker.plans.forEach { (id, title, selected) ->
                    FitChoiceChip(
                        label = title,
                        selected = selected,
                        onClick = { onEvent(ExerciseDetailEvent.Ui.PlanToggled(id)) },
                        role = Role.Checkbox,
                    )
                }
                if (picker.plans.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onEvent(ExerciseDetailEvent.Ui.PlanDayChanged(-1)) }) { Text("−") }
                        Text(picker.dayLabel, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { onEvent(ExerciseDetailEvent.Ui.PlanDayChanged(1)) }) { Text("+") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(ExerciseDetailEvent.Ui.PlanConfirmClicked) },
                enabled = !picker.isLoading && picker.plans.any { it.third },
                modifier = Modifier.testTag("exercise_plan_confirm"),
            ) { Text(stringResource(R.string.exercise_save)) }
        },
        dismissButton = {
            TextButton(onClick = { onEvent(ExerciseDetailEvent.Ui.PlanPickerDismissed) }) { Text(stringResource(R.string.exercise_cancel)) }
        },
    )
}

@Composable
private fun ExerciseCardContent(
    card: ExerciseDetailUiState.Content.Card,
    onEvent: (ExerciseDetailEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    onPickPhoto: (() -> Unit)?,
    author: AuthorBadgeUiState.Badge?,
    onAuthorClick: () -> Unit,
) {
    val accent = FitThemeTokens.colors.activityAccent
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("exercise_detail"),
    ) {
        // Шапка: назад, автор чужой карточки и галочка «Добавить в этот день» (или «Поделиться»).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.28f), MaterialTheme.colorScheme.background)))
                .padding(Spacing.medium),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBackClick) { Icon(FitIcons.ChevronLeft, contentDescription = stringResource(R.string.common_back)) }
                if (author != null) {
                    // Кто выложил упражнение: аватар и имя, нажатие открывает профиль.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onAuthorClick)
                            .testTag("exercise_author"),
                    ) {
                        AuthorAvatarButton(author, onAuthorClick)
                        Text(
                            text = author.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = Spacing.small),
                        )
                    }
                } else {
                    Box(Modifier.weight(1f))
                }
                if (card.quickAdd) {
                    Surface(
                        onClick = { onEvent(ExerciseDetailEvent.Ui.QuickAddClicked) },
                        enabled = !card.isBusy,
                        shape = CircleShape,
                        color = accent,
                        contentColor = Color.Black,
                        modifier = Modifier.size(48.dp).testTag("exercise_quick_add"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(FitIcons.Check, contentDescription = stringResource(R.string.exercise_add_to_this_day))
                        }
                    }
                } else if (!card.isRecordOnly) {
                    IconButton(onClick = { onEvent(ExerciseDetailEvent.Ui.ShareClicked) }, modifier = Modifier.testTag("exercise_share")) {
                        Icon(FitIcons.Share, contentDescription = stringResource(R.string.exercise_share))
                    }
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 60.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                // Обложка: фото крупно, как у блюда. Камера — только у своего упражнения.
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (card.photo != null) {
                        RemotePhoto(
                            ref = card.photo,
                            contentDescription = card.title,
                            modifier = Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(Spacing.cardRadius)).testTag("exercise_photo"),
                        ) {
                            Icon(FitIcons.Exercise, contentDescription = null, tint = accent, modifier = Modifier.size(44.dp))
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp)
                                .clip(RoundedCornerShape(Spacing.cardRadius))
                                .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.30f), FitThemeTokens.colors.sunsetAccent.copy(alpha = 0.16f)))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier.size(84.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(FitIcons.Exercise, contentDescription = null, tint = accent, modifier = Modifier.size(42.dp)) }
                        }
                    }
                    if (onPickPhoto != null) {
                        Surface(
                            onClick = onPickPhoto,
                            shape = CircleShape,
                            color = accent,
                            contentColor = Color.Black,
                            shadowElevation = 4.dp,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).size(48.dp).testTag("exercise_detail_photo"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(FitIcons.Camera, contentDescription = stringResource(R.string.exercise_photo), modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
                Text(
                    text = card.kindLabel.uppercase() + (card.badge?.let { " · ${it.uppercase()}" }.orEmpty()),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                    color = accent,
                )
                Text(
                    text = card.title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("exercise_title"),
                )
                Text(card.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
                card.statusLabel?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        // Действия: как у карточек блюд и продуктов; у записи без карточки их нет.
        if (!card.isRecordOnly) Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Spacing.medium, vertical = Spacing.small),
            horizontalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            ActionPill(
                icon = if (card.isFavorite) FitIcons.Heart else FitIcons.HeartOutline,
                label = card.likesLabel,
                tint = if (card.isFavorite) FitThemeTokens.colors.sunsetAccent else MaterialTheme.colorScheme.onSurface,
                tag = "exercise_detail_like",
            ) { onEvent(ExerciseDetailEvent.Ui.FavoriteClicked) }
            if (card.canAddToDay) {
                ActionPill(FitIcons.Plus, stringResource(R.string.exercise_add_to_day), tag = "exercise_detail_add_to_day") {
                    onEvent(ExerciseDetailEvent.Ui.QuickAddClicked)
                }
            }
            ActionPill(FitIcons.Calendar, stringResource(R.string.exercise_to_plan), tag = "exercise_detail_to_plan") {
                onEvent(ExerciseDetailEvent.Ui.ToPlanClicked)
            }
            if (!card.isOwn) {
                ActionPill(
                    icon = if (card.canAddToMine) FitIcons.Bookmark else FitIcons.CheckCircle,
                    label = card.addToMineLabel,
                    tag = "exercise_detail_add_to_mine",
                    enabled = card.canAddToMine && !card.isBusy,
                ) { onEvent(ExerciseDetailEvent.Ui.AddToMineClicked) }
            }
            if (card.isOwn) {
                ActionPill(FitIcons.Edit, stringResource(R.string.exercise_edit), tag = "exercise_detail_edit") {
                    onEvent(ExerciseDetailEvent.Ui.EditClicked)
                }
                ActionPill(FitIcons.Trash, stringResource(R.string.exercise_delete), tag = "exercise_detail_delete") {
                    onEvent(ExerciseDetailEvent.Ui.DeleteClicked)
                }
            }
        }
        card.publishLabel?.let { label ->
            TextButton(
                onClick = { onEvent(ExerciseDetailEvent.Ui.PublishClicked) },
                enabled = !card.isBusy,
                modifier = Modifier.padding(horizontal = Spacing.small).testTag("exercise_publish"),
            ) { Text(label) }
        }
        card.copiesLabel?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Spacing.medium))
        }

        val session = card.session
        if (session != null) WorkoutSessionPanel(card, session, onEvent) else WorkoutPanel(card, onEvent)
        if (card.records.isNotEmpty()) RecordsPanel(card.records)
        if (card.history.isNotEmpty()) HistoryPanel(card.history)

        if (card.description.isNotBlank()) Section(stringResource(R.string.exercise_description_hint), card.description)
        if (card.instructions.isNotBlank()) Section(stringResource(R.string.exercise_instructions_hint), card.instructions)
        Box(modifier = Modifier.height(Spacing.extraLarge))
    }
}

/** Тренировка дня: подходы с весом (память прошлого раза) или минуты, отдых, запись в день. */
@Composable
private fun WorkoutPanel(card: ExerciseDetailUiState.Content.Card, onEvent: (ExerciseDetailEvent.Ui) -> Unit) {
    val accent = FitThemeTokens.colors.activityAccent
    PanelSurface(tag = "exercise_workout") {
        Text(stringResource(R.string.exercise_today_title), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        card.lastTimeLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        card.suggestionLabel?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = accent,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        card.sets.forEachIndexed { index, set ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                Box(
                    modifier = Modifier.size(30.dp).clip(CircleShape).background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) { Text(set.number, fontWeight = FontWeight.Bold, color = accent) }
                OutlinedTextField(
                    value = set.reps,
                    onValueChange = { onEvent(ExerciseDetailEvent.Ui.SetRepsChanged(index, it)) },
                    label = { Text(stringResource(R.string.exercise_set_reps)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("exercise_set_reps_$index"),
                )
                OutlinedTextField(
                    value = set.weight,
                    onValueChange = { onEvent(ExerciseDetailEvent.Ui.SetWeightChanged(index, it)) },
                    label = { Text(stringResource(R.string.exercise_set_weight)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f).testTag("exercise_set_weight_$index"),
                )
                IconButton(onClick = { onEvent(ExerciseDetailEvent.Ui.RemoveSetClicked(index)) }) {
                    Icon(FitIcons.Close, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (card.isStrength) {
            TextButton(onClick = { onEvent(ExerciseDetailEvent.Ui.AddSetClicked) }, modifier = Modifier.testTag("exercise_add_set")) {
                Icon(FitIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
                Box(Modifier.width(6.dp))
                Text(stringResource(R.string.exercise_add_set))
            }
        } else {
            OutlinedTextField(
                value = card.minutes,
                onValueChange = { onEvent(ExerciseDetailEvent.Ui.WorkoutMinutesChanged(it)) },
                label = { Text(stringResource(R.string.exercise_minutes_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("exercise_minutes"),
            )
        }
        RestRow(card, onEvent)
        if (card.caloriesLabel.isNotBlank()) {
            Text(card.caloriesLabel, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (card.canStartWorkout && !card.isEditingRecord) {
            OutlinedButton(
                onClick = { onEvent(ExerciseDetailEvent.Ui.StartWorkoutClicked) },
                shape = RoundedCornerShape(Spacing.buttonRadius),
                border = BorderStroke(1.dp, accent),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("exercise_start_workout"),
            ) {
                Icon(FitIcons.Lightning, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Box(Modifier.width(8.dp))
                Text(stringResource(R.string.exercise_start_workout), color = accent, fontWeight = FontWeight.Bold)
            }
        }
        Button(
            onClick = { onEvent(ExerciseDetailEvent.Ui.LogClicked) },
            enabled = !card.isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
            shape = RoundedCornerShape(Spacing.buttonRadius),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("exercise_log"),
        ) {
            Text(
                stringResource(if (card.isEditingRecord) R.string.exercise_save_changes else R.string.exercise_log),
                fontWeight = FontWeight.Bold,
            )
        }
        if (card.isEditingRecord) {
            TextButton(
                onClick = { onEvent(ExerciseDetailEvent.Ui.DeleteRecordClicked) },
                enabled = !card.isBusy,
                modifier = Modifier.fillMaxWidth().testTag("exercise_delete_record"),
            ) { Text(stringResource(R.string.exercise_delete_record), color = MaterialTheme.colorScheme.error) }
        }
    }
}

/** Режим тренировки: подход → отдых с отсчётом и вибрацией → следующий подход; итог и запись. */
@Composable
private fun WorkoutSessionPanel(
    card: ExerciseDetailUiState.Content.Card,
    session: WorkoutSessionUi,
    onEvent: (ExerciseDetailEvent.Ui) -> Unit,
) {
    val accent = FitThemeTokens.colors.activityAccent
    PanelSurface(tag = "exercise_session") {
        Text(session.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black))
        card.restEndsAtMs?.let { endsAt ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = accent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().testTag("exercise_session_rest"),
            ) {
                Row(modifier = Modifier.padding(Spacing.medium), verticalAlignment = Alignment.CenterVertically) {
                    Icon(FitIcons.Clock, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
                    RestCountdown(endsAt, Modifier.weight(1f).padding(start = Spacing.small), large = true)
                    TextButton(onClick = { onEvent(ExerciseDetailEvent.Ui.SkipRestClicked) }) { Text(stringResource(R.string.exercise_skip_rest)) }
                }
            }
        }
        session.sets.forEachIndexed { index, set ->
            val description = stringResource(R.string.exercise_set_done, set.number)
            Surface(
                onClick = { onEvent(ExerciseDetailEvent.Ui.SetDoneClicked(index)) },
                shape = RoundedCornerShape(18.dp),
                color = when {
                    set.isCurrent -> accent.copy(alpha = 0.16f)
                    else -> MaterialTheme.colorScheme.surfaceContainer
                },
                border = BorderStroke(1.dp, if (set.isCurrent) accent else FitThemeTokens.colors.glassBorderLevel1),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = description }
                    .testTag("exercise_session_set_$index"),
            ) {
                Row(modifier = Modifier.padding(horizontal = Spacing.medium, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(set.number, fontWeight = FontWeight.Black, color = accent, modifier = Modifier.width(28.dp))
                    Text(set.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (set.isDone) accent else Color.Transparent)
                            .drawBehind { if (!set.isDone) drawCircle(color = accent, style = Stroke(width = 2.dp.toPx())) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (set.isDone) Icon(FitIcons.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        session.summary?.let {
            Text(it, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.testTag("exercise_session_summary"))
        }
        if (!session.isFinished) RestRow(card, onEvent, showStart = false)
        Button(
            onClick = { onEvent(ExerciseDetailEvent.Ui.FinishWorkoutClicked) },
            enabled = !card.isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
            shape = RoundedCornerShape(Spacing.buttonRadius),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("exercise_finish_workout"),
        ) { Text(stringResource(R.string.exercise_finish_workout), fontWeight = FontWeight.Bold) }
        TextButton(
            onClick = { onEvent(ExerciseDetailEvent.Ui.StopWorkoutClicked) },
            modifier = Modifier.fillMaxWidth().testTag("exercise_stop_workout"),
        ) { Text(stringResource(R.string.exercise_stop_workout)) }
    }
}

/** Отдых между подходами: значок часов, выбранное время (нажатие — выбор или своё) и запуск отсчёта. */
@Composable
private fun RestRow(card: ExerciseDetailUiState.Content.Card, onEvent: (ExerciseDetailEvent.Ui) -> Unit, showStart: Boolean = true) {
    val accent = FitThemeTokens.colors.activityAccent
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    val endsAt = card.restEndsAtMs
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
        modifier = Modifier.fillMaxWidth().testTag("exercise_rest_timer"),
    ) {
        Icon(FitIcons.Clock, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        if (endsAt != null && showStart) {
            RestCountdown(endsAt, Modifier.weight(1f))
            TextButton(onClick = { onEvent(ExerciseDetailEvent.Ui.SkipRestClicked) }) { Text(stringResource(R.string.exercise_rest_stop)) }
        } else {
            val choose = stringResource(R.string.exercise_rest_choose, card.restLabel)
            Surface(
                onClick = { isChoosing = true },
                shape = RoundedCornerShape(50),
                color = accent.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = choose }.testTag("exercise_rest_choose"),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(card.restLabel, color = accent, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                stringResource(R.string.exercise_rest_title),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (showStart) {
                TextButton(onClick = { onEvent(ExerciseDetailEvent.Ui.RestStartClicked) }, modifier = Modifier.testTag("exercise_rest_start")) {
                    Text(stringResource(R.string.exercise_rest_start))
                }
            }
        }
    }
    if (isChoosing) RestDialog(card, onEvent, onDismiss = { isChoosing = false })
}

/** Выбор отдыха: готовые варианты или своё время секундами (90) или минутами и секундами (1:30). */
@Composable
private fun RestDialog(card: ExerciseDetailUiState.Content.Card, onEvent: (ExerciseDetailEvent.Ui) -> Unit, onDismiss: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.exercise_rest_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.medium), modifier = Modifier.testTag("exercise_rest_dialog")) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.small),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    card.restOptions.forEach { (seconds, label, selected) ->
                        FitChoiceChip(label = label, selected = selected, onClick = {
                            onEvent(ExerciseDetailEvent.Ui.RestPresetSelected(seconds))
                            onDismiss()
                        })
                    }
                }
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it.filter { char -> char.isDigit() || char == ':' || char == '.' }.take(6) },
                    label = { Text(stringResource(R.string.exercise_rest_custom_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("exercise_rest_custom"),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (typed.isNotBlank()) onEvent(ExerciseDetailEvent.Ui.RestCustomEntered(typed))
                    onDismiss()
                },
                modifier = Modifier.testTag("exercise_rest_apply"),
            ) { Text(stringResource(R.string.exercise_rest_apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.exercise_cancel)) } },
    )
}

/** Отсчёт отдыха до [endsAtMs]: перерисовывается раз в четверть секунды, только пока экран виден. */
@Composable
private fun RestCountdown(endsAtMs: Long, modifier: Modifier = Modifier, large: Boolean = false) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endsAtMs) {
        while (now < endsAtMs) {
            delay(COUNTDOWN_TICK_MILLIS)
            now = System.currentTimeMillis()
        }
    }
    val left = ((endsAtMs - now + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).coerceAtLeast(0L).toInt()
    Text(
        stringResource(R.string.exercise_rest_left, ExerciseLabels.timer(left)),
        style = (if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium).copy(fontWeight = FontWeight.Black),
        color = FitThemeTokens.colors.activityAccent,
        modifier = modifier.testTag("exercise_rest_left"),
    )
}

private const val COUNTDOWN_TICK_MILLIS = 250L
private const val MILLIS_PER_SECOND = 1_000L

@Composable
private fun PanelSurface(tag: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(Spacing.cardRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel1),
        modifier = Modifier.fillMaxWidth().padding(Spacing.medium).testTag(tag),
    ) {
        Column(modifier = Modifier.padding(Spacing.medium), verticalArrangement = Arrangement.spacedBy(Spacing.small), content = content)
    }
}

/** Личные рекорды: плитки с крупным числом, как сводка в фитнес-браслетах. */
@Composable
private fun RecordsPanel(records: List<Pair<String, String>>) {
    val accent = FitThemeTokens.colors.activityAccent
    Column(modifier = Modifier.padding(horizontal = Spacing.medium).testTag("exercise_records")) {
        Text(stringResource(R.string.exercise_records_title), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small), modifier = Modifier.fillMaxWidth().padding(top = Spacing.small)) {
            records.forEach { (label, value) ->
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black), color = accent, maxLines = 1)
                        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryPanel(history: List<Pair<String, String>>) {
    Column(
        modifier = Modifier.padding(Spacing.medium).testTag("exercise_history"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.exercise_history_title), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        history.forEach { (date, summary) ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(date, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.width(64.dp))
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    tag: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel1),
        modifier = Modifier.heightIn(min = 48.dp).testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, tint = if (enabled) tint else FitThemeTokens.colors.activityAccent, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun Section(title: String, text: String) {
    Column(modifier = Modifier.padding(horizontal = Spacing.medium, vertical = Spacing.small), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Форма упражнения по макету: обложка с камерой, название, вид, мышцы, норма со ступенями, описание. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseForm(
    form: ExerciseFormUi,
    isBusy: Boolean,
    onEvent: (ExerciseDetailEvent.Ui) -> Unit,
    onPickPhoto: (() -> Unit)?,
) {
    val accent = FitThemeTokens.colors.activityAccent
    Column(modifier = Modifier.fillMaxSize().testTag("exercise_form")) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.small, vertical = Spacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { onEvent(ExerciseDetailEvent.Ui.CancelEditClicked) }, modifier = Modifier.testTag("exercise_form_close")) {
                Icon(FitIcons.Close, contentDescription = stringResource(R.string.exercise_close))
            }
            Text(
                text = stringResource(if (form.isNew) R.string.exercise_new_title else R.string.exercise_edit_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.size(48.dp))
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.medium),
        ) {
            FormCover(form, onPickPhoto)
            FormField(form.title, R.string.exercise_title_hint, ExerciseField.TITLE, onEvent, tag = "exercise_form_title")
            // Вид упражнения: сегменты в одной «пилюле», выбранный — оранжевый.
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(3.dp)) {
                    form.kinds.forEach { (kind, label) ->
                        val selected = kind == form.kind
                        Surface(
                            onClick = { onEvent(ExerciseDetailEvent.Ui.KindSelected(kind)) },
                            shape = RoundedCornerShape(50),
                            color = if (selected) accent else Color.Transparent,
                            contentColor = if (selected) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("exercise_form_kind_${kind.name}"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                            }
                        }
                    }
                }
            }
            Text(stringResource(R.string.exercise_muscles_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                form.muscleOptions.forEach { (muscle, selected) ->
                    FitChoiceChip(
                        label = muscle,
                        selected = selected,
                        onClick = { onEvent(ExerciseDetailEvent.Ui.MuscleToggled(muscle)) },
                        role = Role.Checkbox,
                        modifier = Modifier.testTag("exercise_form_muscle_$muscle"),
                    )
                }
            }
            FormField(form.muscleGroup, R.string.exercise_muscle_hint, ExerciseField.MUSCLE, onEvent)
            Surface(
                shape = RoundedCornerShape(Spacing.cardRadius),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel1),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(Spacing.medium), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                    Text(stringResource(R.string.exercise_norm_title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                        StepperTile(form.sets, R.string.exercise_sets_hint, ExerciseField.SETS, onEvent, Modifier.weight(1f))
                        StepperTile(form.reps, R.string.exercise_reps_hint, ExerciseField.REPS, onEvent, Modifier.weight(1f))
                        StepperTile(form.minutes, R.string.exercise_minutes_hint, ExerciseField.MINUTES, onEvent, Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.exercise_met_hint), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        StepButton("−", R.string.exercise_less) { onEvent(ExerciseDetailEvent.Ui.FieldStepped(ExerciseField.MET, -1)) }
                        Text(form.metLabel, color = accent, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("exercise_form_met"))
                        StepButton("+", R.string.exercise_more) { onEvent(ExerciseDetailEvent.Ui.FieldStepped(ExerciseField.MET, 1)) }
                    }
                }
            }
            FormField(form.description, R.string.exercise_description_hint, ExerciseField.DESCRIPTION, onEvent, singleLine = false)
            FormField(form.instructions, R.string.exercise_instructions_hint, ExerciseField.INSTRUCTIONS, onEvent, singleLine = false)
            form.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        // Кнопка всегда видна внизу, даже при открытой клавиатуре; отмена — крестик сверху.
        Button(
            onClick = { onEvent(ExerciseDetailEvent.Ui.SaveClicked) },
            enabled = !isBusy,
            shape = RoundedCornerShape(Spacing.buttonRadius),
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().padding(Spacing.medium).height(52.dp).testTag("exercise_form_save"),
        ) { Text(stringResource(R.string.exercise_save), fontWeight = FontWeight.Bold) }
    }
}

/** Обложка формы: выбранное фото или пунктирное поле «Добавить фото». */
@Composable
private fun FormCover(form: ExerciseFormUi, onPickPhoto: (() -> Unit)?) {
    val accent = FitThemeTokens.colors.activityAccent
    val shape = RoundedCornerShape(Spacing.cardRadius)
    val photo = form.photo
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (photo != null) 190.dp else 150.dp)
            .clip(shape)
            .then(if (onPickPhoto != null) Modifier.clickable(onClick = onPickPhoto) else Modifier)
            .testTag("exercise_form_photo"),
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            RemotePhoto(ref = photo, contentDescription = form.title, modifier = Modifier.fillMaxSize()) {
                Icon(FitIcons.Exercise, contentDescription = null, tint = accent, modifier = Modifier.size(40.dp))
            }
            if (onPickPhoto != null) {
                Surface(
                    shape = CircleShape,
                    color = accent,
                    contentColor = Color.Black,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(FitIcons.Camera, contentDescription = stringResource(R.string.exercise_photo), modifier = Modifier.size(22.dp))
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(accent.copy(alpha = 0.08f))
                    .drawBehind {
                        drawRoundRect(
                            color = accent,
                            style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                            cornerRadius = CornerRadius(Spacing.cardRadius.toPx()),
                        )
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                Box(
                    modifier = Modifier.size(56.dp).clip(CircleShape).background(accent),
                    contentAlignment = Alignment.Center,
                ) { Icon(FitIcons.Camera, contentDescription = null, tint = Color.Black, modifier = Modifier.size(24.dp)) }
                Text(stringResource(R.string.exercise_photo_add), color = accent, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.exercise_photo_add_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Плитка нормы: подпись, число (можно вписать) и кнопки «−»/«+». */
@Composable
private fun StepperTile(value: String, label: Int, field: ExerciseField, onEvent: (ExerciseDetailEvent.Ui) -> Unit, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 6.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = { onEvent(ExerciseDetailEvent.Ui.FieldChanged(field, it)) },
                singleLine = true,
                textStyle = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
                cursorBrush = SolidColor(FitThemeTokens.colors.activityAccent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.Center) {
                        if (value.isEmpty()) Text("—", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inner()
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("exercise_form_${field.name.lowercase()}"),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepButton("−", R.string.exercise_less) { onEvent(ExerciseDetailEvent.Ui.FieldStepped(field, -1)) }
                StepButton("+", R.string.exercise_more) { onEvent(ExerciseDetailEvent.Ui.FieldStepped(field, 1)) }
            }
        }
    }
}

@Composable
private fun StepButton(symbol: String, description: Int, onClick: () -> Unit) {
    val label = stringResource(description)
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
        Text(symbol, color = FitThemeTokens.colors.activityAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FormField(
    value: String,
    label: Int,
    field: ExerciseField,
    onEvent: (ExerciseDetailEvent.Ui) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    tag: String = "exercise_form_${field.name.lowercase()}",
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onEvent(ExerciseDetailEvent.Ui.FieldChanged(field, it)) },
        label = { Text(stringResource(label)) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = modifier.testTag(tag),
    )
}
