package dev.andre.nutritionist.android.ui.screens

import dev.andre.nutritionist.android.ui.components.LoadOnce
import dev.andre.nutritionist.presentation.inbox.InboxBadgeViewModel
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.layout.padding
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.screens.daynote.CoachNoteCards
import dev.andre.nutritionist.presentation.daynote.CoachNotesEvent
import dev.andre.nutritionist.presentation.daynote.CoachNotesViewModel
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.addmeal.AddMealEvent
import dev.andre.nutritionist.presentation.addmeal.AddMealNews
import dev.andre.nutritionist.presentation.addmeal.NewCardKind
import dev.andre.nutritionist.presentation.addmeal.AddMealViewModel
import dev.andre.nutritionist.presentation.catalog.CatalogTab
import dev.andre.nutritionist.presentation.dashboard.DiaryEvent
import dev.andre.nutritionist.presentation.dashboard.DiaryNews
import dev.andre.nutritionist.presentation.dashboard.DiaryViewModel
import dev.andre.nutritionist.presentation.model.MealRecordUiModel
import kotlin.time.Clock
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import dev.andre.nutritionist.domain.model.MealPlanTemplateId

/**
 * Stateful Route главного экрана Дневника питания (Dashboard).
 * Подключён к [DiaryViewModel] и [AddMealViewModel] (KoTEA) для реактивной загрузки записей из Room,
 * расчёта КБЖУ и бюджета по реальному профилю, переключения дней/недель календаря и выбора блюд (@fitapp_4).
 */
@Composable
fun DashboardRoute(
    onNavigateToRegistration: () -> Unit = {},
    onDestinationSelected: (AppDestination) -> Unit = {},
    onNavigateToAiPlan: (Long, Int) -> Unit = { _, _ -> },
    onNavigateToAiGenerator: (MealType, Long, Int) -> Unit = { _, _, _ -> },
    onNavigateToCatalog: (CatalogTab, MealType, Long) -> Unit = { _, _, _ -> },
    onCreateCard: (NewCardKind, MealType, Long) -> Unit = { _, _, _ -> },
    onOpenPlan: (MealPlanTemplateId) -> Unit = {},
    onEditMealRecord: (MealRecordUiModel, Long) -> Unit = { _, _ -> },
    isAiRecipeVisible: Boolean = false,
    pendingDeletedRecord: MealRecord? = null,
    onPendingDeletedRecordConsumed: () -> Unit = {},
    onAddMealClick: (MealType) -> Unit = {},
    onMealItemClick: (MealRecordId) -> Unit = {},
    onNotificationsClick: () -> Unit = {},
    /** Рацион открывается поиском в дневнике: в нижней панели его больше нет. */
    onSearchClick: (() -> Unit)? = null,
    /** Кольцо нагрузки открывает сегодняшний день активности. */
    /** Открыть тренировку выбранного в дневнике дня (полночь, мс). */
    onOpenToday: ((Long) -> Unit)? = null,
    onAddExercise: ((Long) -> Unit)? = null,
    modifier: Modifier = Modifier,
    currentDestination: AppDestination = AppDestination.Dashboard,
    diaryViewModel: DiaryViewModel = koinViewModel(),
    addMealViewModel: AddMealViewModel = koinViewModel(),
    authRepository: AuthRepository = koinInject(),
    badgeViewModel: InboxBadgeViewModel = koinViewModel(),
    coachNotesViewModel: CoachNotesViewModel = koinViewModel(),
    writeTarget: dev.andre.nutritionist.domain.coaching.DiaryWriteTarget = koinInject(),
) {
    // Свой дневник: записи меню «+» снова идут себе, даже если тренер не вернулся в дневник клиента.
    LaunchedEffect(writeTarget) { writeTarget.writeOwn() }
    val currentUserId = authRepository.getUserId() ?: UserId("testuser")
    val hasUnread by badgeViewModel.hasUnread.collectAsStateWithLifecycle()
    LaunchedEffect(currentUserId) { badgeViewModel.watch(currentUserId) }
    // Новый ViewModel (в том числе после выгрузки приложения из памяти) открывает сегодняшний день.
    val initialEpochMs = remember(diaryViewModel) { Clock.System.now().toEpochMilliseconds() }
    val snackbarHostState = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.common_undo)
    var activeMealType by remember { mutableStateOf<MealType?>(null) }

    LoadOnce(diaryViewModel, currentUserId) {
        diaryViewModel.dispatch(
            DiaryEvent.Ui.DateSelected(
                dateEpochMs = initialEpochMs,
                userId = currentUserId,
            ),
        )
    }

    LaunchedEffect(pendingDeletedRecord) {
        if (pendingDeletedRecord != null) {
            diaryViewModel.dispatch(DiaryEvent.Ui.ShowExternalDeletedRecord(pendingDeletedRecord))
            onPendingDeletedRecordConsumed()
        }
    }

    LaunchedEffect(diaryViewModel, undoLabel) {
        diaryViewModel.news.collect { news ->
            when (news) {
                is DiaryNews.ShowSnackbar -> snackbarHostState.showSnackbar(news.message)
                is DiaryNews.ShowUndoPlan -> {
                    val result = snackbarHostState.showSnackbar(
                        message = news.message,
                        actionLabel = undoLabel,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        diaryViewModel.dispatch(DiaryEvent.Ui.UndoPlanApply(news.records))
                    }
                }
                is DiaryNews.ShowUndoDeleteRecord -> {
                    val result = snackbarHostState.showSnackbar(
                        message = news.message,
                        actionLabel = undoLabel,
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        diaryViewModel.dispatch(DiaryEvent.Ui.UndoDeleteRecord)
                    }
                }
            }
        }
    }

    LaunchedEffect(addMealViewModel) {
        addMealViewModel.news.collect { news ->
            when (news) {
                is AddMealNews.NavigateToAiGenerator -> {
                    activeMealType = null
                    onNavigateToAiGenerator(news.mealType, news.dateEpochMs, news.targetCalories)
                }
                is AddMealNews.NavigateToCatalog -> {
                    activeMealType = null
                    onNavigateToCatalog(news.initialTab, news.mealType, news.dateEpochMs)
                }
                is AddMealNews.NavigateToCreate -> {
                    activeMealType = null
                    onCreateCard(news.kind, news.mealType, news.dateEpochMs)
                }
                AddMealNews.Dismiss -> activeMealType = null
                is AddMealNews.ShowSnackbar -> snackbarHostState.showSnackbar(news.message)
            }
        }
    }

    val uiState by diaryViewModel.state.collectAsStateWithLifecycle()

    val coachNotes by coachNotesViewModel.state.collectAsStateWithLifecycle()
    // Пока дневник не выбрал дату, показывается сегодняшний день.
    val notesDate = uiState.selectedDateEpochMs.takeIf { it > 0L } ?: initialEpochMs
    LaunchedEffect(currentUserId) {
        coachNotesViewModel.dispatch(CoachNotesEvent.Ui.Opened(currentUserId, notesDate))
    }
    LaunchedEffect(notesDate) {
        coachNotesViewModel.dispatch(CoachNotesEvent.Ui.DateSelected(notesDate))
    }

    val activityScope = androidx.compose.runtime.rememberCoroutineScope()
    MainScreen(
        state = uiState,
        activity = {
            dev.andre.nutritionist.android.ui.screens.activity.ActivityRoute(
                dateEpochMs = uiState.selectedDateEpochMs,
                onMessage = { message -> activityScope.launch { snackbarHostState.showSnackbar(message) } },
                onOpenToday = onOpenToday?.let { open -> { open(notesDate) } },
                onAddExercise = onAddExercise?.let { add -> { add(notesDate) } },
            )
        },
        coachNotes = {
            CoachNoteCards(
                coachNotes.notes,
                modifier = Modifier.padding(start = Spacing.medium, end = Spacing.medium, bottom = 14.dp),
            )
        },
        currentDestination = currentDestination,
        onNotificationsClick = onNotificationsClick,
        hasUnreadNotifications = hasUnread,
        onSearchClick = onSearchClick,
        onDaySelected = { dateEpochMs ->
            diaryViewModel.dispatch(
                DiaryEvent.Ui.DateSelected(
                    dateEpochMs = dateEpochMs,
                    userId = currentUserId,
                ),
            )
        },
        onPreviousWeekClick = {
            diaryViewModel.dispatch(DiaryEvent.Ui.PreviousWeekClicked)
        },
        onNextWeekClick = {
            diaryViewModel.dispatch(DiaryEvent.Ui.NextWeekClicked)
        },
        onToggleMealSection = { mealType ->
            diaryViewModel.dispatch(DiaryEvent.Ui.ToggleMealSection(mealType))
        },
        onPlanDismissClick = { diaryViewModel.dispatch(DiaryEvent.Ui.PlanHidden(it)) },
        onPlanClick = { diaryViewModel.dispatch(DiaryEvent.Ui.PlanChipClicked(it)) },
        onPlanLongClick = onOpenPlan,
        onPlanDateToggled = { diaryViewModel.dispatch(DiaryEvent.Ui.PlanDateToggled(it)) },
        onPlanMonthShifted = { diaryViewModel.dispatch(DiaryEvent.Ui.PlanMonthShifted(it)) },
        onPlanDatesConfirmed = { diaryViewModel.dispatch(DiaryEvent.Ui.PlanDatesConfirmed) },
        onPlanCalendarDismiss = { diaryViewModel.dispatch(DiaryEvent.Ui.PlanCalendarDismissed) },
        onAddPlanClick = { diaryViewModel.dispatch(DiaryEvent.Ui.PlanPickerOpened) },
        onPlanPicked = { diaryViewModel.dispatch(DiaryEvent.Ui.PlanShown(it)) },
        onPlanPickerDismiss = { diaryViewModel.dispatch(DiaryEvent.Ui.PlanPickerClosed) },
        onOpenMyPlans = {
            diaryViewModel.dispatch(DiaryEvent.Ui.PlanPickerClosed)
            onDestinationSelected(AppDestination.MealPlans())
        },
        onDeleteRecordClick = { recordId ->
            diaryViewModel.dispatch(DiaryEvent.Ui.DeleteRecord(recordId))
        },
        onToggleFavoriteClick = { recordId ->
            diaryViewModel.dispatch(DiaryEvent.Ui.ToggleFavorite(recordId))
        },
        onMoveRecordToMeal = { recordId, targetMealType ->
            diaryViewModel.dispatch(
                DiaryEvent.Ui.MoveRecordToMeal(
                    recordId = recordId,
                    targetMealType = targetMealType,
                ),
            )
        },
        onScaleMeal = { id, delta -> diaryViewModel.dispatch(DiaryEvent.Ui.ScaleRecord(id, delta)) },
        onCopyDayClick = { diaryViewModel.dispatch(DiaryEvent.Ui.CopyDayClicked) },
        onCopyDayConfirm = { diaryViewModel.dispatch(DiaryEvent.Ui.CopyDayConfirmed(it)) },
        onCopyDayDismiss = { diaryViewModel.dispatch(DiaryEvent.Ui.CopyDayDismissed) },
        onAddNutritionClick = { onNavigateToAiPlan(uiState.selectedDateEpochMs, uiState.dailySummary.dailyTargetCalories) },
        onGenerateBreakfast = {
            addMealViewModel.dispatch(
                AddMealEvent.Ui.Open(MealType.BREAKFAST, uiState.selectedDateEpochMs, uiState.dailySummary.dailyTargetCalories),
            )
            addMealViewModel.dispatch(AddMealEvent.Ui.AiGenerateClicked)
        },
        onAddMealClick = { mealType ->
            activeMealType = mealType
            addMealViewModel.dispatch(
                AddMealEvent.Ui.Open(
                    mealType = mealType,
                    dateEpochMs = uiState.selectedDateEpochMs,
                    dailyTargetCalories = uiState.dailySummary.dailyTargetCalories,
                ),
            )
            onAddMealClick(mealType)
        },
        onMealItemClick = { recordId ->
            val entry = uiState.mealSections
                .asSequence()
                .flatMap { it.entries.asSequence() }
                .firstOrNull { it.id == recordId }
            if (entry != null) {
                onEditMealRecord(entry, uiState.selectedDateEpochMs)
            }
            onMealItemClick(recordId)
        },
        onCompleteProfileClick = onNavigateToRegistration,
        onDestinationSelected = onDestinationSelected,
        onRetryClick = {
            diaryViewModel.dispatch(DiaryEvent.Ui.Retry)
        },
        snackbarHostState = snackbarHostState,
        modifier = if (isAiRecipeVisible) modifier.blur(14.dp) else modifier,
    )

    if (activeMealType != null) {
        val addMealUiState by addMealViewModel.state.collectAsStateWithLifecycle()
        AddMealBottomSheet(
            uiState = addMealUiState,
            onEvent = addMealViewModel::dispatch,
        )
    }
}

