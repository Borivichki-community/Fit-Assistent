package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.ui.screens.AddMealBottomSheet
import dev.andre.nutritionist.android.ui.screens.progress.ClientProgressRoute
import dev.andre.nutritionist.domain.coaching.DiaryWriteTarget
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.addmeal.AddMealEvent
import dev.andre.nutritionist.presentation.addmeal.AddMealNews
import dev.andre.nutritionist.presentation.addmeal.AddMealViewModel
import dev.andre.nutritionist.presentation.catalog.CatalogTab
import dev.andre.nutritionist.presentation.coaching.ClientDiaryEvent
import dev.andre.nutritionist.presentation.coaching.ClientDiaryNews
import dev.andre.nutritionist.presentation.coaching.ClientDiaryViewModel
import dev.andre.nutritionist.presentation.coaching.ClientEntryTarget
import dev.andre.nutritionist.presentation.addmeal.NewCardKind
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

/**
 * Дневник клиента у тренера. «+» открывает то же меню, что в своём дневнике: каталог, ИИ, свой рецепт или продукт,
 * сохранённая еда. Пока тренер на этих экранах, новые записи уходят в дневник клиента ([DiaryWriteTarget]).
 */
@Composable
fun ClientDiaryRoute(
    coachId: UserId,
    studentId: UserId,
    onBackClick: () -> Unit,
    onNavigateToMealPlans: () -> Unit,
    // Без значений по умолчанию: иначе кнопки меню «+» молча ничего не делают там, где их забыли передать.
    onNavigateToAiGenerator: (MealType, Long, Int) -> Unit,
    onNavigateToCatalog: (CatalogTab, MealType, Long) -> Unit,
    onCreateCard: (NewCardKind, MealType, Long) -> Unit,
    /** Запись клиента открывается тем же экраном блюда или продукта, что запись своего дневника. */
    onEditRecord: (MealRecord, Long) -> Unit,
    /** Тренировка клиента: открыть запись (карточка, запись) или выбрать новое упражнение. */
    onEditWorkout: (dev.andre.nutritionist.domain.model.ExerciseCardId?, dev.andre.nutritionist.domain.model.ExerciseRecordId) -> Unit = { _, _ -> },
    onAddWorkout: () -> Unit = {},
    /** Аналитика клиента за всё время работы. */
    onOpenAnalytics: () -> Unit = {},
    modifier: Modifier = Modifier,
    openAssign: Boolean = false,
    onOpenRecipe: (RecipeId) -> Unit = {},
    onOpenProduct: (ProductId) -> Unit = {},
    viewModel: ClientDiaryViewModel = koinViewModel(key = studentId.raw),
    addMealViewModel: AddMealViewModel = koinViewModel(key = "coach_add_${studentId.raw}"),
    writeTarget: DiaryWriteTarget = koinInject(),
) {
    var addingFor by remember { mutableStateOf<ClientEntryTarget?>(null) }
    // Тренер ушёл на экран каталога, ИИ или новой карточки: по возвращении дневник клиента перечитывается.
    var isAwayAdding by rememberSaveable { mutableStateOf(false) }

    LifecycleResumeEffect(studentId) {
        if (isAwayAdding) {
            isAwayAdding = false
            writeTarget.writeOwn()
            viewModel.dispatch(ClientDiaryEvent.Ui.Retry)
        }
        onPauseOrDispose { }
    }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(coachId, studentId) {
        viewModel.dispatch(ClientDiaryEvent.Ui.Load(coachId, studentId, openAssign))
    }

    /** Записи меню «+» пойдут в дневник клиента с его нормами и съеденным за день. */
    fun leaveToAdd(go: () -> Unit) {
        val target = addingFor ?: return
        val context = target.context
        writeTarget.writeForClient(
            DiaryWriteTarget.Client(
                clientId = target.clientId,
                goal = context?.goal,
                dailyBudget = context?.dailyBudget,
                eaten = context?.eaten.orEmpty(),
            ),
        )
        isAwayAdding = true
        addingFor = null
        go()
    }

    LaunchedEffect(addMealViewModel) {
        addMealViewModel.news.collect { news ->
            when (news) {
                is AddMealNews.NavigateToAiGenerator ->
                    leaveToAdd { onNavigateToAiGenerator(news.mealType, news.dateEpochMs, news.targetCalories) }
                is AddMealNews.NavigateToCatalog ->
                    leaveToAdd { onNavigateToCatalog(news.initialTab, news.mealType, news.dateEpochMs) }
                is AddMealNews.NavigateToCreate -> leaveToAdd { onCreateCard(news.kind, news.mealType, news.dateEpochMs) }
                AddMealNews.Dismiss -> addingFor = null
                is AddMealNews.ShowSnackbar -> snackbarHostState.showSnackbar(news.message)
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is ClientDiaryNews.ShowSnackbar -> snackbarHostState.showSnackbar(news.message)
                is ClientDiaryNews.OpenRecipe -> onOpenRecipe(news.id)
                is ClientDiaryNews.OpenProduct -> onOpenProduct(news.id)
                ClientDiaryNews.OpenPlans -> onNavigateToMealPlans()
                // Новая запись - меню дневника; запись открывается экраном блюда или продукта, как в своём дневнике.
                is ClientDiaryNews.EditWorkout -> {
                    writeTarget.writeForClient(
                        DiaryWriteTarget.Client(clientId = news.clientId, editingWorkout = news.record, day = news.date),
                    )
                    isAwayAdding = true
                    val record = news.record
                    if (record != null) onEditWorkout(record.cardId, record.id) else onAddWorkout()
                }
                is ClientDiaryNews.EditEntry -> when (val record = news.target.record) {
                    null -> {
                        addingFor = news.target
                        addMealViewModel.dispatch(
                            AddMealEvent.Ui.Open(
                                mealType = news.target.mealType,
                                dateEpochMs = noonOf(news.target),
                                dailyTargetCalories = news.target.context?.goal?.calories?.toInt() ?: 0,
                            ),
                        )
                    }
                    else -> {
                        val context = news.target.context
                        writeTarget.writeForClient(
                            DiaryWriteTarget.Client(
                                clientId = news.target.clientId,
                                goal = context?.goal,
                                dailyBudget = context?.dailyBudget,
                                eaten = context?.eaten.orEmpty(),
                                editing = record,
                            ),
                        )
                        isAwayAdding = true
                        onEditRecord(record, noonOf(news.target))
                    }
                }
            }
        }
    }

    // Счётчик жестов «потянуть вниз»: по нему замеры и фото клиента перечитываются.
    var refreshTick by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    ClientDiaryScreen(
        state = state,
        onEvent = viewModel::dispatch,
        onBackClick = onBackClick,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
        progress = { ClientProgressRoute(studentId, refreshTick) },
        onOpenAnalytics = onOpenAnalytics,
        onRefresh = {
            viewModel.dispatch(ClientDiaryEvent.Ui.Refresh)
            refreshTick++
        },
    )
    if (addingFor != null) {
        val addMealUiState by addMealViewModel.state.collectAsStateWithLifecycle()
        AddMealBottomSheet(uiState = addMealUiState, onEvent = addMealViewModel::dispatch)
    }
}

/** Полдень выбранного дня клиента: так запись точно попадает в этот день. */
private fun noonOf(target: ClientEntryTarget): Long =
    LocalDateTime(target.date.year, target.date.month, target.date.day, 12, 0)
        .toInstant(TimeZone.currentSystemDefault())
        .toEpochMilliseconds()
