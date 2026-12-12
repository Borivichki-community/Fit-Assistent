package dev.andre.nutritionist.android.ui.screens.statistics

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.export.rememberReportSaver
import dev.andre.nutritionist.android.ui.screens.settings.SettingsDialogs
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.presentation.settings.SettingsDialog
import dev.andre.nutritionist.presentation.settings.SettingsEvent
import dev.andre.nutritionist.presentation.settings.SettingsNews
import dev.andre.nutritionist.presentation.settings.SettingsViewModel
import dev.andre.nutritionist.presentation.statistics.WorkoutStatisticsEvent
import dev.andre.nutritionist.presentation.statistics.WorkoutStatisticsViewModel
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.android.ui.screens.progress.ProgressDynamics
import dev.andre.nutritionist.android.ui.screens.progress.ProgressEditorDialog
import dev.andre.nutritionist.android.ui.screens.progress.ProgressPhotosRoute
import dev.andre.nutritionist.android.ui.screens.progress.ProgressSelectedDay
import dev.andre.nutritionist.android.ui.screens.progress.ProgressWeek
import dev.andre.nutritionist.presentation.progress.ProgressEvent
import dev.andre.nutritionist.presentation.progress.ProgressUiState
import dev.andre.nutritionist.presentation.progress.ProgressViewModel
import dev.andre.nutritionist.presentation.statistics.StatisticsEvent
import dev.andre.nutritionist.presentation.statistics.StatisticsNews
import dev.andre.nutritionist.presentation.statistics.StatisticsViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

/**
 * Статистика: вкладки «Питание», «Упражнения» и «Мой прогресс» — у клиента и у тренера.
 * Выбор дня в прогрессе выделяет столбик в диаграмме питания и наоборот. Экспорт всех данных — PDF из заголовка.
 */
@Composable
fun StatisticsRoute(
    onNotificationsClick: () -> Unit,
    onDestinationSelected: (AppDestination) -> Unit,
    viewModel: StatisticsViewModel = koinViewModel(),
    progressViewModel: ProgressViewModel = koinViewModel(key = "own_progress"),
    workoutViewModel: WorkoutStatisticsViewModel = koinViewModel(key = "workout_statistics"),
    exportViewModel: SettingsViewModel = koinViewModel(key = "statistics_export"),
    authRepository: AuthRepository = koinInject(),
    dispatchers: CoroutineDispatchers = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val progress by progressViewModel.state.collectAsStateWithLifecycle()
    val workouts by workoutViewModel.state.collectAsStateWithLifecycle()
    val export by exportViewModel.state.collectAsStateWithLifecycle()
    // «Мой прогресс» есть и у тренера: он тоже следит за своим весом и замерами.
    val showProgress = true
    val userId = authRepository.getUserId()
    var section by rememberSaveable { mutableStateOf(StatisticsSection.MEALS) }
    val snackbarHostState = remember { SnackbarHostState() }
    val reportSaver = rememberReportSaver(dispatchers) { saved -> exportViewModel.dispatch(SettingsEvent.Ui.ExportFinished(saved)) }
    LaunchedEffect(userId) {
        if (userId != null) {
            exportViewModel.dispatch(
                SettingsEvent.Ui.Load(
                    userId = userId,
                    displayName = authRepository.getUserDisplayName(),
                    email = authRepository.getUserEmail(),
                ),
            )
        }
    }
    LaunchedEffect(exportViewModel) {
        exportViewModel.news.collect { news ->
            when (news) {
                is SettingsNews.SaveExportFile -> reportSaver.save(news.document)
                is SettingsNews.ShowMessage -> launch { snackbarHostState.showSnackbar(news.message) }
                // Остальное — дела экрана настроек: отсюда эти события не запускаются.
                SettingsNews.AccountDeletionAccepted, SettingsNews.ShareJournal, is SettingsNews.ApplyLanguage -> Unit
            }
        }
    }

    // Каждое возвращение на экран перечитывает дневник и профиль.
    LifecycleResumeEffect(viewModel) {
        userId?.let { viewModel.dispatch(StatisticsEvent.Ui.Opened(it)) }
        workoutViewModel.opened()
        onPauseOrDispose {}
    }
    LaunchedEffect(userId, showProgress) {
        if (showProgress && userId != null) progressViewModel.dispatch(ProgressEvent.Ui.Load(userId, isOwn = true))
    }

    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                StatisticsNews.OpenNotifications -> onNotificationsClick()
            }
        }
    }

    val onProgressEvent: (ProgressEvent.Ui) -> Unit = { event ->
        progressViewModel.dispatch(event)
        if (event is ProgressEvent.Ui.DaySelected) viewModel.dispatch(StatisticsEvent.Ui.BarSelected(event.day))
    }
    StatisticsScreen(
        state = state,
        onEvent = { event ->
            viewModel.dispatch(event)
            if (showProgress && event is StatisticsEvent.Ui.BarSelected) {
                progressViewModel.dispatch(ProgressEvent.Ui.DaySelected(event.date))
            }
        },
        onDestinationSelected = onDestinationSelected,
        progress = if (showProgress && userId != null) {
            { progressItems(progress, onProgressEvent) { ProgressPhotosRoute(userId, isOwn = true) } }
        } else {
            null
        },
        exercises = { workoutStatisticsItems(workouts) { workoutViewModel.dispatch(WorkoutStatisticsEvent.Ui.PeriodSelected(it)) } },
        section = section,
        onSectionSelected = { section = it },
        onExportClick = { exportViewModel.dispatch(SettingsEvent.Ui.DialogRequested(SettingsDialog.EXPORT)) },
    )
    if (showProgress) progress.editor?.let { ProgressEditorDialog(it, onProgressEvent) }
    export.dialog?.let { SettingsDialogs(dialog = it, onEvent = exportViewModel::dispatch) }
    androidx.compose.foundation.layout.Box(modifier = androidx.compose.ui.Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
        SnackbarHost(snackbarHostState, modifier = androidx.compose.ui.Modifier.padding(bottom = 96.dp))
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.progressItems(
    state: ProgressUiState,
    onEvent: (ProgressEvent.Ui) -> Unit,
    photos: @Composable () -> Unit,
) {

    item("progress_title") {
        Text(
            text = stringResource(R.string.statistics_progress_title),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
        )
    }
    item("progress_week") { ProgressWeek(state, onEvent) }
    state.selectedDay?.let { day -> item("progress_day") { ProgressSelectedDay(day, onEvent) } }
    item("progress_photos") { photos() }
    when (val content = state.content) {
        ProgressUiState.Content.Loading -> Unit
        is ProgressUiState.Content.Empty -> item("progress_empty") {
            Text(content.message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        is ProgressUiState.Content.Success -> item("progress_dynamics") {
            ProgressDynamics(content) { onEvent(ProgressEvent.Ui.MetricSelected(it)) }
        }
    }
}
