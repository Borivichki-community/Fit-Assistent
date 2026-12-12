package dev.andre.nutritionist.android.ui.screens.activity

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.LoadRing
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.presentation.activity.ActivityEvent
import dev.andre.nutritionist.presentation.activity.ActivityUiState
import dev.andre.nutritionist.presentation.activity.HealthUi
import dev.andre.nutritionist.presentation.activity.ActivityViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

/**
 * Сегодняшний день активности: большое кольцо нагрузки, шаги и калории, тренировки дня. Отсюда добавляют
 * упражнения из каталога — их подходы и веса запоминаются к следующему разу.
 */
@Composable
fun TodayActivityRoute(
    todayEpochMs: Long,
    onBackClick: () -> Unit,
    onAddExercise: () -> Unit,
    onOpenCard: (ExerciseCardId?, dev.andre.nutritionist.domain.model.ExerciseRecordId) -> Unit,
    /** Выбранный на экране день: с него записываются упражнения из каталога. */
    onDayChanged: (kotlinx.datetime.LocalDate) -> Unit = {},
    viewModel: ActivityViewModel = koinViewModel(key = "today_activity"),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.day) { state.day?.let(onDayChanged) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(todayEpochMs) { viewModel.dispatch(ActivityEvent.Ui.DayChanged(todayEpochMs)) }
    // Вернувшись с карточки упражнения, данные Health Connect перечитываются.
    LifecycleResumeEffect(viewModel) {
        viewModel.dispatch(ActivityEvent.Ui.HealthPermissionAnswered)
        onPauseOrDispose {}
    }
    TodayActivityScreen(
        state = state,
        onEvent = viewModel::dispatch,
        onBackClick = onBackClick,
        onAddExercise = onAddExercise,
        onOpenCard = onOpenCard,
        snackbarHostState = snackbarHostState,
        onMessage = { scope.launch { snackbarHostState.showSnackbar(it) } },
    )
}

@Composable
fun TodayActivityScreen(
    state: ActivityUiState,
    onEvent: (ActivityEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    onAddExercise: () -> Unit,
    onOpenCard: (ExerciseCardId?, dev.andre.nutritionist.domain.model.ExerciseRecordId) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onMessage: (String) -> Unit = {},
) {
    val tokens = FitThemeTokens.colors
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).testTag("today_activity"),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(tokens.activityAccent.copy(alpha = 0.22f), MaterialTheme.colorScheme.background)))
                    .padding(Spacing.medium),
            ) {
                IconButton(onClick = onBackClick) { Icon(FitIcons.ChevronLeft, contentDescription = stringResource(R.string.common_back)) }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.medium),
                ) {
                    Text(
                        state.dayTitle,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                        modifier = Modifier.testTag("today_day_title"),
                    )
                    LoadRing(
                        progress = state.ring.progress,
                        value = state.ring.value,
                        label = stringResource(R.string.today_ring_label) + " · " + state.ring.label,
                        size = 200.dp,
                        stroke = 16.dp,
                        valueSize = 44.sp,
                        modifier = Modifier.testTag("today_ring"),
                    )
                    if (state.ring.burnedLabel.isNotBlank()) {
                        Text(state.ring.burnedLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small), modifier = Modifier.fillMaxWidth()) {
                        MetricTile(stringResource(R.string.today_steps), state.ring.steps, tokens.emeraldAccent, Modifier.weight(1f))
                        MetricTile(stringResource(R.string.today_active), state.ring.activeCalories, tokens.activityAccent, Modifier.weight(1f))
                        MetricTile(stringResource(R.string.today_workouts), state.ring.workouts, tokens.planAccent, Modifier.weight(1f))
                    }
                }
            }
            Column(modifier = Modifier.padding(horizontal = Spacing.medium), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                if (state.week.isNotEmpty()) {
                    WeekStrain(
                        days = state.week,
                        selectedUtcMillis = state.dayUtcMillis,
                        onDayClick = { onEvent(ActivityEvent.Ui.DaySelected(it)) },
                        onDatePicked = { onEvent(ActivityEvent.Ui.DatePicked(it)) },
                    )
                }
                if (state.muscles.isNotEmpty()) MuscleLoad(state.muscles)
                Button(
                    onClick = onAddExercise,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.activityAccent, contentColor = Color.Black),
                    shape = RoundedCornerShape(Spacing.buttonRadius),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("today_add_exercise"),
                ) {
                    Icon(FitIcons.Plus, contentDescription = null)
                    Text(stringResource(R.string.today_add_exercise), fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                }
                if (state.exercises.isEmpty()) {
                    Text(stringResource(R.string.today_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.exercises.forEach { exercise ->
                    Surface(
                        // Запись открывается для правки подходов и веса.
                        onClick = { onOpenCard(exercise.cardId, exercise.id) },
                        shape = RoundedCornerShape(Spacing.innerCardRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, tokens.glassBorderLevel1),
                        modifier = Modifier.fillMaxWidth().testTag("today_exercise_${exercise.id.raw}"),
                    ) {
                        Row(modifier = Modifier.padding(Spacing.medium), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(40.dp).background(tokens.activityAccent.copy(alpha = 0.16f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { Icon(FitIcons.Exercise, contentDescription = null, tint = tokens.activityAccent, modifier = Modifier.size(20.dp)) }
                            Column(modifier = Modifier.weight(1f).padding(horizontal = Spacing.medium)) {
                                Text(exercise.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text(exercise.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onEvent(ActivityEvent.Ui.DeleteClicked(exercise.id)) }) {
                                Icon(FitIcons.Trash, contentDescription = stringResource(R.string.activity_delete), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                // Разрешения Health Connect запрашивает дневник; здесь только сводка и пояснения.
                if (state.health !is HealthUi.Connect) HealthBlock(state.health, onEvent)
                Box(Modifier.height(Spacing.extraLarge))
            }
        }
    }
}

/** Нагрузка за неделю Пн–Вс по шкале 0–21: выбранный день ярче, нажатие на столбик открывает день, календарь — любую дату. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun WeekStrain(
    days: List<dev.andre.nutritionist.presentation.activity.StrainDayUi>,
    selectedUtcMillis: Long?,
    onDayClick: (kotlinx.datetime.LocalDate) -> Unit,
    onDatePicked: (Long) -> Unit,
) {
    val tokens = FitThemeTokens.colors
    var isPicking by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (isPicking) {
        val pickerState = androidx.compose.material3.rememberDatePickerState(initialSelectedDateMillis = selectedUtcMillis)
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { isPicking = false },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let(onDatePicked)
                        isPicking = false
                    },
                    modifier = Modifier.testTag("today_date_ok"),
                ) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { isPicking = false }) { Text(stringResource(android.R.string.cancel)) }
            },
        ) { androidx.compose.material3.DatePicker(state = pickerState) }
    }
    Surface(
        shape = RoundedCornerShape(Spacing.innerCardRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().testTag("today_week"),
    ) {
        Column(modifier = Modifier.padding(Spacing.medium), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.today_week_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { isPicking = true }, modifier = Modifier.size(36.dp).testTag("today_calendar")) {
                    Icon(FitIcons.Calendar, contentDescription = stringResource(R.string.today_pick_date), tint = tokens.activityAccent, modifier = Modifier.size(20.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(120.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                days.forEach { day ->
                    val date = day.day
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (day.isToday) tokens.activityAccent.copy(alpha = 0.10f) else Color.Transparent)
                            .then(
                                if (date != null && !day.isFuture) {
                                    Modifier.clickable { onDayClick(date) }
                                } else {
                                    Modifier
                                },
                            )
                            .padding(vertical = 4.dp)
                            .testTag("today_week_bar_${day.label}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Text(day.value, style = MaterialTheme.typography.labelSmall, color = if (day.isToday) tokens.activityAccent else MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((70 * day.fraction.coerceAtLeast(0.04f)).dp)
                                .background(
                                    when {
                                        day.isToday -> Brush.verticalGradient(listOf(tokens.activityAccent, tokens.sunsetAccent))
                                        day.isFuture -> Brush.verticalGradient(listOf(tokens.activityAccent.copy(alpha = 0.12f), tokens.activityAccent.copy(alpha = 0.08f)))
                                        else -> Brush.verticalGradient(listOf(tokens.activityAccent.copy(alpha = 0.45f), tokens.activityAccent.copy(alpha = 0.25f)))
                                    },
                                    RoundedCornerShape(6.dp),
                                ),
                        )
                        Text(day.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal))
                    }
                }
            }
        }
    }
}

/** Сколько подходов получили мышцы за неделю. */
@Composable
private fun MuscleLoad(muscles: List<dev.andre.nutritionist.presentation.activity.MuscleLoadUi>) {
    val tokens = FitThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(Spacing.innerCardRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().testTag("today_muscles"),
    ) {
        Column(modifier = Modifier.padding(Spacing.medium), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.today_muscles_title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            muscles.forEach { muscle ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                    Text(muscle.muscle, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(88.dp))
                    Box(modifier = Modifier.weight(1f).height(8.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(4.dp))) {
                        Box(modifier = Modifier.fillMaxWidth(muscle.fraction).height(8.dp).background(tokens.planAccent, RoundedCornerShape(4.dp)))
                    }
                    Text(muscle.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
