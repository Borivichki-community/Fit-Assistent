package dev.andre.nutritionist.presentation.coaching

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.data.remote.WorkoutRemoteDataSource
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.ProgressEntry
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.repository.ProgressRepository
import dev.andre.nutritionist.domain.usecase.WorkoutStats
import dev.andre.nutritionist.presentation.statistics.WorkoutBarUi
import dev.andre.nutritionist.presentation.statistics.WorkoutKpiUi
import dev.andre.nutritionist.presentation.statistics.WorkoutRowUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Clock

/** Всё, что тренер видит о клиенте за время работы: питание, тренировки и замеры с начала связи. */
data class ClientAnalyticsState(
    val studentId: UserId = UserId(""),
    val today: LocalDate? = null,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data object Failed : Content
        data class Loaded(
            val since: LocalDate,
            val meals: List<MealRecord>,
            val workouts: List<ExerciseRecord>,
            val progress: List<ProgressEntry>,
        ) : Content
    }
}

sealed interface ClientAnalyticsEvent {
    sealed interface Ui : ClientAnalyticsEvent {
        data class Load(val studentId: UserId, val today: LocalDate) : Ui
        data object Retry : Ui
    }

    sealed interface Internal : ClientAnalyticsEvent {
        data class Loaded(val content: ClientAnalyticsState.Content.Loaded) : Internal
        data object Failed : Internal
    }
}

sealed interface ClientAnalyticsCommand {
    data class Load(val studentId: UserId, val today: LocalDate) : ClientAnalyticsCommand
}

sealed interface ClientAnalyticsNews

class ClientAnalyticsUpdate :
    DslUpdate<ClientAnalyticsState, ClientAnalyticsEvent, ClientAnalyticsCommand, ClientAnalyticsNews>() {
    override fun NextBuilder<ClientAnalyticsState, ClientAnalyticsCommand, ClientAnalyticsNews>.update(event: ClientAnalyticsEvent) {
        when (event) {
            is ClientAnalyticsEvent.Ui.Load -> {
                state { copy(studentId = event.studentId, today = event.today, content = ClientAnalyticsState.Content.Loading) }
                commands(ClientAnalyticsCommand.Load(event.studentId, event.today))
            }
            ClientAnalyticsEvent.Ui.Retry -> {
                val today = state.today ?: return
                state { copy(content = ClientAnalyticsState.Content.Loading) }
                commands(ClientAnalyticsCommand.Load(state.studentId, today))
            }
            is ClientAnalyticsEvent.Internal.Loaded -> state { copy(content = event.content) }
            ClientAnalyticsEvent.Internal.Failed -> state { copy(content = ClientAnalyticsState.Content.Failed) }
        }
    }
}

class ClientAnalyticsCommandsFlowHandler(
    private val coaching: CoachingRepository,
    private val diary: DiaryRepository,
    private val workouts: WorkoutRemoteDataSource? = null,
    private val progress: ProgressRepository? = null,
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : CommandsFlowHandler<ClientAnalyticsCommand, ClientAnalyticsEvent> {

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun handle(commands: Flow<ClientAnalyticsCommand>): Flow<ClientAnalyticsEvent> = commands.flatMapMerge { command ->
        flow {
            when (command) {
                is ClientAnalyticsCommand.Load -> emit(load(command.studentId, command.today))
            }
        }
    }

    private suspend fun load(studentId: UserId, today: LocalDate): ClientAnalyticsEvent = try {
        val zone = timeZone()
        // Начало работы — создание связи; без даты берётся последний год.
        val since = coaching.getCoachLinks().getOrNull().orEmpty()
            .filter { it.studentId == studentId }
            .mapNotNull { it.createdAt?.toLocalDateTime(zone)?.date }
            .minOrNull()
            ?.coerceAtMost(today)
            ?: today.minus(DEFAULT_DAYS, DateTimeUnit.DAY)
        val meals = diary.getRange(since.toString(), today.toString(), targetUserId = studentId, timeZone = zone.id).getOrThrow()
        val sets = workouts?.list(since, today, studentId)?.getOrNull().orEmpty()
        progress?.refresh(studentId, since, today)
        val measures = progress?.observe(studentId)?.first().orEmpty().filter { it.day in since..today && !it.isEmpty }
        ClientAnalyticsEvent.Internal.Loaded(ClientAnalyticsState.Content.Loaded(since, meals, sets, measures.sortedBy { it.day }))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        ClientAnalyticsEvent.Internal.Failed
    }

    private companion object {
        const val DEFAULT_DAYS = 365
    }
}

data class ClientAnalyticsUiState(
    val title: String = "Аналитика за всё время",
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data class Failed(val message: String) : Content
        data class Success(
            val periodLabel: String,
            val kpis: List<WorkoutKpiUi>,
            val caloriesTitle: String,
            val calories: List<WorkoutBarUi>,
            val workoutsTitle: String,
            val workouts: List<WorkoutBarUi>,
            val topDishes: List<WorkoutRowUi>,
            val topExercises: List<WorkoutRowUi>,
            val progress: List<WorkoutRowUi>,
        ) : Content
    }
}

class ClientAnalyticsUiStateMapper(
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : UiStateMapper<ClientAnalyticsState, ClientAnalyticsUiState> {

    override fun map(state: ClientAnalyticsState): ClientAnalyticsUiState = ClientAnalyticsUiState(
        content = when (val content = state.content) {
            ClientAnalyticsState.Content.Loading -> ClientAnalyticsUiState.Content.Loading
            ClientAnalyticsState.Content.Failed ->
                ClientAnalyticsUiState.Content.Failed("Аналитика не загрузилась: нужна связь и доступ к дневнику клиента")
            is ClientAnalyticsState.Content.Loaded -> success(content, state.today ?: content.since)
        },
    )

    private fun success(data: ClientAnalyticsState.Content.Loaded, today: LocalDate): ClientAnalyticsUiState.Content.Success {
        val zone = timeZone()
        val days = data.since.daysUntil(today) + 1
        val mealDays = data.meals.groupBy { it.recordedAt.toLocalDateTime(zone).date }
        val kcalPerDay = mealDays.mapValues { (_, list) -> list.sumOf { it.nutrition.calories } }
        val avgKcal = if (kcalPerDay.isEmpty()) 0 else (kcalPerDay.values.sum() / kcalPerDay.size).roundToInt()
        val loggedDays = mealDays.size
        val workoutDays = data.workouts.map { it.day }.distinct().size
        val weights = data.progress.mapNotNull { entry -> entry.weightKg?.let { entry.day to it } }
        val weightLabel = if (weights.size >= 2) {
            val change = weights.last().second - weights.first().second
            "${decimal(weights.first().second)} → ${decimal(weights.last().second)} кг (${if (change > 0) "+" else ""}${decimal(change)})"
        } else {
            weights.lastOrNull()?.let { "${decimal(it.second)} кг" } ?: "нет замеров"
        }
        return ClientAnalyticsUiState.Content.Success(
            periodLabel = "Вместе с ${data.since.day} ${MONTHS[data.since.month.ordinal]} ${data.since.year} · $days ${daysWord(days)}",
            kpis = listOf(
                WorkoutKpiUi("Дней с питанием", "$loggedDays из $days"),
                WorkoutKpiUi("Калорий в день", if (avgKcal > 0) "$avgKcal ккал" else "—"),
                WorkoutKpiUi("Дней с тренировкой", "$workoutDays из $days"),
                WorkoutKpiUi("Тренировки", "${data.workouts.size} · ${data.workouts.sumOf { it.minutes }} мин"),
                WorkoutKpiUi("Сожжено", "${data.workouts.sumOf { it.caloriesBurned }} ккал"),
                WorkoutKpiUi("Вес", weightLabel),
            ),
            caloriesTitle = "Калории в среднем по неделям",
            calories = weekly(data.since, today) { from, to ->
                val values = kcalPerDay.filterKeys { it in from..to }.values
                if (values.isEmpty()) 0.0 else values.sum() / values.size
            }.let { weeks -> bars(weeks) { it.roundToInt().toString() } },
            workoutsTitle = "Тренировки по неделям",
            workouts = weekly(data.since, today) { from, to -> data.workouts.count { it.day in from..to }.toDouble() }
                .let { weeks -> bars(weeks) { it.roundToInt().toString() } },
            topDishes = data.meals.groupBy { it.nameSnapshot.trim() }.entries.sortedByDescending { it.value.size }.take(TOP)
                .let { top ->
                    val max = top.firstOrNull()?.value?.size ?: 1
                    top.map { (name, list) -> WorkoutRowUi(name, "${list.size} ${timesWord(list.size)}", list.size.toFloat() / max) }
                },
            topExercises = data.workouts.groupBy { it.name.trim() }.entries.sortedByDescending { it.value.size }.take(TOP)
                .let { top ->
                    val max = top.firstOrNull()?.value?.size ?: 1
                    top.map { (name, list) ->
                        val best = WorkoutStats.records(list)?.bestWeightKg?.takeIf { it > 0.0 }
                        WorkoutRowUi(name, "${list.size} ${timesWord(list.size)}" + (best?.let { " · до ${decimal(it)} кг" } ?: ""), list.size.toFloat() / max)
                    }
                },
            progress = data.progress.takeLast(TOP).reversed().map { entry ->
                WorkoutRowUi(
                    title = "${entry.day.day} ${MONTHS[entry.day.month.ordinal]}",
                    subtitle = listOfNotNull(
                        entry.weightKg?.let { "вес ${decimal(it)} кг" },
                        entry.waistCm?.let { "талия ${decimal(it)}" },
                        entry.hipsCm?.let { "бёдра ${decimal(it)}" },
                        entry.chestCm?.let { "грудь ${decimal(it)}" },
                        entry.comment.takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                )
            },
        )
    }

    /** Значение каждой недели от начала работы; показываются последние полгода. */
    private fun weekly(since: LocalDate, today: LocalDate, value: (LocalDate, LocalDate) -> Double): List<Pair<LocalDate, Double>> {
        val weeks = (since.daysUntil(today) / WEEK + 1).coerceAtMost(MAX_WEEKS)
        val start = today.minus((weeks * WEEK) - 1, DateTimeUnit.DAY)
        return (0 until weeks).map { index ->
            val from = start.plus(index * WEEK, DateTimeUnit.DAY)
            from to value(maxOf(from, since), from.plus(WEEK - 1, DateTimeUnit.DAY))
        }
    }

    private fun bars(weeks: List<Pair<LocalDate, Double>>, label: (Double) -> String): List<WorkoutBarUi> {
        val max = weeks.maxOfOrNull { it.second }?.takeIf { it > 0.0 } ?: 1.0
        return weeks.map { (from, value) ->
            WorkoutBarUi("${from.day}.${(from.month.ordinal + 1).toString().padStart(2, '0')}", (value / max).toFloat(), label(value))
        }
    }

    private fun decimal(value: Double): String {
        val tenths = kotlin.math.round(value * 10).toLong()
        val sign = if (tenths < 0) "-" else ""
        val abs = kotlin.math.abs(tenths)
        return if (abs % 10 == 0L) "$sign${abs / 10}" else "$sign${abs / 10},${abs % 10}"
    }

    private fun timesWord(count: Int): String = if (count % 100 !in 11..14 && count % 10 in 2..4) "раза" else "раз"

    private fun daysWord(count: Int): String = when {
        count % 100 in 11..14 -> "дней"
        count % 10 == 1 -> "день"
        count % 10 in 2..4 -> "дня"
        else -> "дней"
    }

    private companion object {
        const val WEEK = 7
        const val MAX_WEEKS = 26
        const val TOP = 5
        val MONTHS = listOf(
            "января", "февраля", "марта", "апреля", "мая", "июня",
            "июля", "августа", "сентября", "октября", "ноября", "декабря",
        )
    }
}

class ClientAnalyticsViewModel(
    update: ClientAnalyticsUpdate,
    commandsFlowHandler: ClientAnalyticsCommandsFlowHandler,
    private val uiStateMapper: ClientAnalyticsUiStateMapper,
    private val clock: () -> LocalDate = { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date },
) : ViewModel() {
    private val store: Store<ClientAnalyticsState, ClientAnalyticsEvent.Ui, ClientAnalyticsNews> = KoteaStoreFactory.create(
        initialState = ClientAnalyticsState(),
        update = update,
        commandsFlowHandler = commandsFlowHandler,
        scope = viewModelScope,
    )

    val state: StateFlow<ClientAnalyticsUiState> = store.state.map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    fun load(studentId: UserId) = store.dispatch(ClientAnalyticsEvent.Ui.Load(studentId, clock()))

    fun dispatch(event: ClientAnalyticsEvent.Ui) = store.dispatch(event)
}
