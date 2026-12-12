package dev.andre.nutritionist.presentation.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.repository.ExerciseCardRepository
import dev.andre.nutritionist.domain.repository.ExerciseRepository
import dev.andre.nutritionist.domain.usecase.WorkoutStats
import dev.andre.nutritionist.presentation.exercises.ExerciseLabels
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Clock

/** Период статистики упражнений: последние 7, 30 или 90 дней до сегодня. */
enum class WorkoutPeriod(val days: Int) { WEEK(7), MONTH(30), QUARTER(90) }

/** Статистика упражнений: тренировки за период, нагрузка по дням, частые упражнения и рекорды. */
data class WorkoutStatisticsState(
    val period: WorkoutPeriod = WorkoutPeriod.WEEK,
    val today: LocalDate? = null,
    val records: List<ExerciseRecord> = emptyList(),
    /** Названия и мышцы карточек: для частых упражнений и нагрузки на мышцы. */
    val muscles: Map<ExerciseCardId, String> = emptyMap(),
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data object Ready : Content
    }
}

sealed interface WorkoutStatisticsEvent {
    sealed interface Ui : WorkoutStatisticsEvent {
        data class Opened(val today: LocalDate) : Ui
        data class PeriodSelected(val period: WorkoutPeriod) : Ui
    }

    sealed interface Internal : WorkoutStatisticsEvent {
        data class RecordsLoaded(val from: LocalDate, val records: List<ExerciseRecord>) : Internal
        data class MusclesLoaded(val muscles: Map<ExerciseCardId, String>) : Internal
    }
}

sealed interface WorkoutStatisticsCommand {
    data class Observe(val from: LocalDate, val to: LocalDate) : WorkoutStatisticsCommand
    data object ObserveMuscles : WorkoutStatisticsCommand
}

/** Разовых уведомлений у раздела нет. */
sealed interface WorkoutStatisticsNews

class WorkoutStatisticsUpdate :
    DslUpdate<WorkoutStatisticsState, WorkoutStatisticsEvent, WorkoutStatisticsCommand, WorkoutStatisticsNews>() {

    override fun NextBuilder<WorkoutStatisticsState, WorkoutStatisticsCommand, WorkoutStatisticsNews>.update(event: WorkoutStatisticsEvent) {
        when (event) {
            is WorkoutStatisticsEvent.Ui.Opened -> {
                if (event.today == state.today) return
                val first = state.today == null
                state { copy(today = event.today, content = WorkoutStatisticsState.Content.Loading) }
                commands(observe(event.today, state.period))
                if (first) commands(WorkoutStatisticsCommand.ObserveMuscles)
            }

            is WorkoutStatisticsEvent.Ui.PeriodSelected -> {
                if (event.period == state.period) return
                state { copy(period = event.period, content = WorkoutStatisticsState.Content.Loading) }
                state.today?.let { commands(observe(it, event.period)) }
            }

            is WorkoutStatisticsEvent.Internal.RecordsLoaded -> {
                val today = state.today ?: return
                // Ответ по старому периоду приходит после переключения: он не нужен.
                if (event.from != from(today, state.period)) return
                state { copy(records = event.records, content = WorkoutStatisticsState.Content.Ready) }
            }

            is WorkoutStatisticsEvent.Internal.MusclesLoaded -> state { copy(muscles = event.muscles) }
        }
    }

    private fun observe(today: LocalDate, period: WorkoutPeriod) = WorkoutStatisticsCommand.Observe(from(today, period), today)
}

internal fun from(today: LocalDate, period: WorkoutPeriod): LocalDate = today.minus(period.days - 1, DateTimeUnit.DAY)

class WorkoutStatisticsCommandsFlowHandler(
    private val exercises: ExerciseRepository,
    private val cards: ExerciseCardRepository? = null,
) : CommandsFlowHandler<WorkoutStatisticsCommand, WorkoutStatisticsEvent> {

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun handle(commands: Flow<WorkoutStatisticsCommand>): Flow<WorkoutStatisticsEvent> = channelFlow {
        var observing: kotlinx.coroutines.Job? = null // mutable by design: новое наблюдение отменяет прежнее
        commands.collect { command ->
            when (command) {
                is WorkoutStatisticsCommand.Observe -> {
                    observing?.cancel()
                    observing = launch {
                        exercises.observeRange(command.from, command.to).collect {
                            send(WorkoutStatisticsEvent.Internal.RecordsLoaded(command.from, it))
                        }
                    }
                }
                WorkoutStatisticsCommand.ObserveMuscles -> launch {
                    (cards?.observeCards() ?: emptyFlow()).collect { list ->
                        send(
                            WorkoutStatisticsEvent.Internal.MusclesLoaded(
                                list.filter { it.muscleGroup.isNotBlank() }.associate { it.id to it.muscleGroup },
                            ),
                        )
                    }
                }
            }
        }
    }
}

data class WorkoutKpiUi(val label: String, val value: String)

/** Столбик нагрузки: день (или неделя для 90 дней) по шкале 0–21. */
data class WorkoutBarUi(val label: String, val fraction: Float, val value: String)

/** Строка списка: «Жим лёжа» — «6 раз · до 80 кг». */
data class WorkoutRowUi(val title: String, val subtitle: String, val fraction: Float = 0f)

data class WorkoutStatisticsUiState(
    val period: WorkoutPeriod = WorkoutPeriod.WEEK,
    val periods: List<Pair<WorkoutPeriod, String>> = PERIOD_LABELS,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content

        /** За период ничего не записано. */
        data class Empty(val message: String) : Content

        data class Success(
            val kpis: List<WorkoutKpiUi>,
            val barsTitle: String,
            val bars: List<WorkoutBarUi>,
            val topExercises: List<WorkoutRowUi>,
            val muscles: List<WorkoutRowUi>,
            val records: List<WorkoutRowUi>,
            val topTitle: String = "Чаще всего",
            val musclesTitle: String = "Нагрузка на мышцы",
            val recordsTitle: String = "Личные рекорды",
        ) : Content
    }

    private companion object {
        val PERIOD_LABELS = listOf(
            WorkoutPeriod.WEEK to "7 дней",
            WorkoutPeriod.MONTH to "30 дней",
            WorkoutPeriod.QUARTER to "90 дней",
        )
    }
}

class WorkoutStatisticsUiStateMapper : UiStateMapper<WorkoutStatisticsState, WorkoutStatisticsUiState> {

    override fun map(state: WorkoutStatisticsState): WorkoutStatisticsUiState = WorkoutStatisticsUiState(
        period = state.period,
        content = when (state.content) {
            WorkoutStatisticsState.Content.Loading -> WorkoutStatisticsUiState.Content.Loading
            WorkoutStatisticsState.Content.Ready -> content(state)
        },
    )

    private fun content(state: WorkoutStatisticsState): WorkoutStatisticsUiState.Content {
        val today = state.today ?: return WorkoutStatisticsUiState.Content.Loading
        val records = state.records
        if (records.isEmpty()) {
            return WorkoutStatisticsUiState.Content.Empty(
                "За ${periodWords(state.period)} упражнений нет. Запишите тренировку на экране «Сегодня» в дневнике",
            )
        }
        val days = records.map { it.day }.distinct().size
        val minutes = records.sumOf { it.minutes }
        val kcal = records.sumOf { it.caloriesBurned }
        val volume = records.sumOf { WorkoutStats.volume(it.sets) }
        return WorkoutStatisticsUiState.Content.Success(
            kpis = listOf(
                WorkoutKpiUi("Дней с тренировкой", "$days из ${state.period.days}"),
                WorkoutKpiUi("Упражнений", records.size.toString()),
                WorkoutKpiUi("Минут", spaced(minutes.toLong())),
                WorkoutKpiUi("Сожжено", "${spaced(kcal.toLong())} ккал"),
                WorkoutKpiUi("Поднято всего", if (volume > 0) "${spaced(volume.roundToInt().toLong())} кг" else "—"),
                WorkoutKpiUi("Средняя нагрузка", average(records, state.period)),
            ),
            barsTitle = if (state.period == WorkoutPeriod.QUARTER) "Нагрузка по неделям" else "Нагрузка по дням",
            bars = bars(records, today, state.period),
            topExercises = top(records),
            muscles = muscles(records, state.muscles),
            records = personalRecords(records),
        )
    }

    private fun average(records: List<ExerciseRecord>, period: WorkoutPeriod): String {
        val byDay = records.groupBy { it.day }.values.map { day -> WorkoutStats.strain(day.sumOf { it.caloriesBurned }) }
        val value = byDay.sum() / period.days
        return "${((value * 10).roundToInt() / 10.0).toString().replace('.', ',')} из 21"
    }

    private fun bars(records: List<ExerciseRecord>, today: LocalDate, period: WorkoutPeriod): List<WorkoutBarUi> {
        val start = from(today, period)
        val kcalByDay = records.groupBy { it.day }.mapValues { (_, day) -> day.sumOf { it.caloriesBurned } }
        return if (period == WorkoutPeriod.QUARTER) {
            // 90 дней — 13 недель: средняя нагрузка недели.
            (0 until period.days step WEEK).map { offset ->
                val weekStart = start.plus(offset, DateTimeUnit.DAY)
                val strains = (0 until WEEK).map { kcalByDay[weekStart.plus(it, DateTimeUnit.DAY)] ?: 0 }.map(WorkoutStats::strain)
                val value = strains.sum() / WEEK
                WorkoutBarUi("${weekStart.day}.${pad(weekStart.month.ordinal + 1)}", (value / WorkoutStats.MAX_STRAIN).toFloat(), oneDecimal(value))
            }
        } else {
            (0 until period.days).map { offset ->
                val day = start.plus(offset, DateTimeUnit.DAY)
                val value = WorkoutStats.strain(kcalByDay[day] ?: 0)
                val label = if (period == WorkoutPeriod.WEEK) DAY_LETTERS[day.dayOfWeek.ordinal] else day.day.toString()
                WorkoutBarUi(label, (value / WorkoutStats.MAX_STRAIN).toFloat(), oneDecimal(value))
            }
        }
    }

    private fun top(records: List<ExerciseRecord>): List<WorkoutRowUi> {
        val groups = records.groupBy { it.name.trim().lowercase() }.values.sortedByDescending { it.size }.take(TOP)
        val max = groups.firstOrNull()?.size ?: return emptyList()
        return groups.map { group ->
            val heaviest = group.flatMap { it.sets }.maxOfOrNull { it.weightKg }?.takeIf { it > 0.0 }
            val minutes = group.sumOf { it.minutes }
            WorkoutRowUi(
                title = group.first().name,
                subtitle = "${group.size} ${times(group.size)}" +
                    (heaviest?.let { " · до ${ExerciseLabels.weight(it)}" } ?: " · $minutes мин"),
                fraction = group.size.toFloat() / max,
            )
        }
    }

    private fun muscles(records: List<ExerciseRecord>, muscles: Map<ExerciseCardId, String>): List<WorkoutRowUi> {
        val sets = records.mapNotNull { record ->
            val muscle = record.cardId?.let(muscles::get) ?: return@mapNotNull null
            muscle to record.sets.size.coerceAtLeast(1)
        }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
        val max = sets.values.maxOrNull() ?: return emptyList()
        return sets.entries.sortedByDescending { it.value }.map { (muscle, count) ->
            WorkoutRowUi(muscle, "$count ${setsWord(count)}", count.toFloat() / max)
        }
    }

    private fun personalRecords(records: List<ExerciseRecord>): List<WorkoutRowUi> =
        records.filter { it.sets.any { set -> set.weightKg > 0.0 } }
            .groupBy { it.name.trim().lowercase() }
            .mapNotNull { (_, group) ->
                val best = WorkoutStats.records(group) ?: return@mapNotNull null
                group.first().name to best
            }
            .sortedByDescending { it.second.estimatedOneRepMaxKg }
            .take(TOP)
            .map { (name, best) ->
                WorkoutRowUi(
                    title = name,
                    subtitle = "Лучший вес ${ExerciseLabels.weight(best.bestWeightKg)} · максимум на раз ≈ " +
                        ExerciseLabels.weight((best.estimatedOneRepMaxKg * 2).roundToInt() / 2.0),
                )
            }

    private fun periodWords(period: WorkoutPeriod): String = when (period) {
        WorkoutPeriod.WEEK -> "последние 7 дней"
        WorkoutPeriod.MONTH -> "последние 30 дней"
        WorkoutPeriod.QUARTER -> "последние 90 дней"
    }

    private fun times(count: Int): String = when {
        count % 100 in 11..14 -> "раз"
        count % 10 in 2..4 -> "раза"
        else -> "раз"
    }

    private fun setsWord(count: Int): String = when {
        count % 100 in 11..14 -> "подходов"
        count % 10 == 1 -> "подход"
        count % 10 in 2..4 -> "подхода"
        else -> "подходов"
    }

    private fun oneDecimal(value: Double): String = ((value * 10).roundToInt() / 10.0).toString().replace('.', ',')

    private fun pad(value: Int): String = value.toString().padStart(2, '0')

    private fun spaced(value: Long): String = value.toString().reversed().chunked(GROUP).joinToString(" ").reversed()

    private companion object {
        const val WEEK = 7
        const val TOP = 5
        const val GROUP = 3
        val DAY_LETTERS = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    }
}

class WorkoutStatisticsViewModel(
    update: WorkoutStatisticsUpdate,
    commandsFlowHandler: WorkoutStatisticsCommandsFlowHandler,
    private val uiStateMapper: WorkoutStatisticsUiStateMapper,
    private val clock: () -> LocalDate = { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date },
) : ViewModel() {

    private val store: Store<WorkoutStatisticsState, WorkoutStatisticsEvent.Ui, WorkoutStatisticsNews> =
        KoteaStoreFactory.create(
            initialState = WorkoutStatisticsState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<WorkoutStatisticsUiState> = store.state
        .map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    val news: Flow<WorkoutStatisticsNews> = store.news

    /** Экран показан: период считается от сегодняшнего дня (после полуночи — от нового). */
    fun opened() = store.dispatch(WorkoutStatisticsEvent.Ui.Opened(clock()))

    fun dispatch(event: WorkoutStatisticsEvent.Ui) = store.dispatch(event)
}
