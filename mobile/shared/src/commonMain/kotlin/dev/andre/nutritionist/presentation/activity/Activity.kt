package dev.andre.nutritionist.presentation.activity

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.activity.ActivitySource
import dev.andre.nutritionist.domain.activity.DayActivity
import dev.andre.nutritionist.domain.activity.HealthActivityGateway
import dev.andre.nutritionist.domain.activity.HealthAvailability
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.repository.ExerciseRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Неделя нагрузки: выбранный день и шесть дней до него. */
private const val WEEK_DAYS = 7

/** Понедельник недели дня: неделя нагрузки календарная, Пн–Вс. */
private fun weekStart(day: LocalDate): LocalDate = day.minus(day.dayOfWeek.ordinal, kotlinx.datetime.DateTimeUnit.DAY)

/** Данные из Health Connect для показа: ещё не читали, нельзя прочитать или прочитаны. */
sealed interface HealthState {
    data object Unknown : HealthState
    data class Blocked(val availability: HealthAvailability) : HealthState
    data class Loaded(val activity: DayActivity) : HealthState
    data object Failed : HealthState
}

data class ActivityState(
    val day: LocalDate? = null,
    val exercises: List<ExerciseRecord> = emptyList(),
    /** Упражнения недели до выбранного дня: столбики нагрузки и нагрузка по мышцам. */
    val week: List<ExerciseRecord> = emptyList(),
    /** Мышцы карточек упражнений: из них собирается нагрузка по мышцам. */
    val cardMuscles: Map<dev.andre.nutritionist.domain.model.ExerciseCardId, String> = emptyMap(),
    val health: HealthState = HealthState.Unknown,
    /** Вес из профиля: по нему и шагам оцениваются активные калории, если Health Connect их не дал. */
    val bodyWeightKg: Double? = null,
    val isInstructionOpen: Boolean = false,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data object Ready : Content
    }

}

sealed interface ActivityEvent {
    sealed interface Ui : ActivityEvent {
        /** Выбранный в дневнике день, полночь по часовому поясу устройства. */
        data class DayChanged(val dateEpochMs: Long) : Ui

        /** Нажат столбик недели. */
        data class DaySelected(val day: LocalDate) : Ui

        /** Дата из календаря: полночь UTC, как её отдаёт DatePicker. */
        data class DatePicked(val utcMillis: Long) : Ui
        data class DeleteClicked(val id: ExerciseRecordId) : Ui
        data object InstructionToggled : Ui
        data object ConnectHealthClicked : Ui

        /** Человек ответил на запрос разрешений Health Connect. */
        data object HealthPermissionAnswered : Ui
    }

    sealed interface Internal : ActivityEvent {
        data class ExercisesLoaded(val day: LocalDate, val exercises: List<ExerciseRecord>) : Internal
        data class WeekLoaded(val day: LocalDate, val week: List<ExerciseRecord>) : Internal
        data class CardMusclesLoaded(val muscles: Map<dev.andre.nutritionist.domain.model.ExerciseCardId, String>) : Internal
        data class HealthChecked(val day: LocalDate, val health: HealthState, val bodyWeightKg: Double? = null) : Internal
    }
}

sealed interface ActivityCommand {
    data class Observe(val day: LocalDate) : ActivityCommand
    data class ObserveWeek(val day: LocalDate) : ActivityCommand
    data class ReadHealth(val day: LocalDate) : ActivityCommand
    data class Delete(val id: ExerciseRecordId) : ActivityCommand
}

sealed interface ActivityNews {
    data class ShowMessage(val message: String) : ActivityNews

    /** Показать системный запрос разрешений Health Connect. */
    data object RequestHealthPermission : ActivityNews

    /** Открыть установку или обновление Health Connect. */
    data object OpenHealthInstall : ActivityNews

    /** Спросить разрешение считать шаги датчиком телефона. */
    data object RequestStepSensorPermission : ActivityNews
}

class ActivityUpdate(
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : DslUpdate<ActivityState, ActivityEvent, ActivityCommand, ActivityNews>() {

    override fun NextBuilder<ActivityState, ActivityCommand, ActivityNews>.update(event: ActivityEvent) {
        when (event) {
            is ActivityEvent.Ui.DayChanged ->
                changeDay(Instant.fromEpochMilliseconds(event.dateEpochMs).toLocalDateTime(timeZone()).date)

            is ActivityEvent.Ui.DaySelected -> changeDay(event.day)

            is ActivityEvent.Ui.DatePicked ->
                changeDay(Instant.fromEpochMilliseconds(event.utcMillis).toLocalDateTime(TimeZone.UTC).date)

            is ActivityEvent.Ui.DeleteClicked -> commands(ActivityCommand.Delete(event.id))

            ActivityEvent.Ui.InstructionToggled -> state { copy(isInstructionOpen = !isInstructionOpen) }

            ActivityEvent.Ui.ConnectHealthClicked -> when (val health = state.health) {
                is HealthState.Blocked -> when (health.availability) {
                    HealthAvailability.NEEDS_PERMISSION -> news(ActivityNews.RequestHealthPermission)
                    HealthAvailability.NEEDS_INSTALL -> news(ActivityNews.OpenHealthInstall)
                    HealthAvailability.NEEDS_SENSOR_PERMISSION -> news(ActivityNews.RequestStepSensorPermission)
                    HealthAvailability.NOT_SUPPORTED, HealthAvailability.READY -> Unit
                }
                HealthState.Failed, HealthState.Unknown, is HealthState.Loaded -> state.day?.let { commands(ActivityCommand.ReadHealth(it)) }
            }

            ActivityEvent.Ui.HealthPermissionAnswered -> state.day?.let { commands(ActivityCommand.ReadHealth(it)) }

            is ActivityEvent.Internal.ExercisesLoaded -> if (event.day == state.day) {
                state { copy(exercises = event.exercises, content = ActivityState.Content.Ready) }
            }

            is ActivityEvent.Internal.WeekLoaded ->
                if (state.day?.let(::weekStart) == weekStart(event.day)) state { copy(week = event.week) }
            is ActivityEvent.Internal.CardMusclesLoaded -> state { copy(cardMuscles = event.muscles) }

            is ActivityEvent.Internal.HealthChecked -> if (event.day == state.day) {
                state { copy(health = event.health, bodyWeightKg = event.bodyWeightKg ?: bodyWeightKg) }
            }

        }
    }

    private fun NextBuilder<ActivityState, ActivityCommand, ActivityNews>.changeDay(day: LocalDate) {
        if (day == state.day) return
        // Неделя та же — столбики уже наблюдаются, меняется только выбранный день.
        val sameWeek = state.day?.let(::weekStart) == weekStart(day)
        state { copy(day = day, exercises = emptyList(), health = HealthState.Unknown, content = ActivityState.Content.Loading) }
        if (sameWeek) {
            commands(ActivityCommand.Observe(day), ActivityCommand.ReadHealth(day))
        } else {
            commands(ActivityCommand.Observe(day), ActivityCommand.ReadHealth(day), ActivityCommand.ObserveWeek(day))
        }
    }
}

class ActivityCommandsFlowHandler(
    private val exercises: ExerciseRepository,
    private val health: HealthActivityGateway? = null,
    private val cards: dev.andre.nutritionist.domain.repository.ExerciseCardRepository? = null,
    private val profiles: dev.andre.nutritionist.domain.repository.ProfileRepository? = null,
    private val userIdProvider: dev.andre.nutritionist.domain.auth.UserIdProvider? = null,
) : CommandsFlowHandler<ActivityCommand, ActivityEvent> {

    override fun handle(commands: Flow<ActivityCommand>): Flow<ActivityEvent> = channelFlow {
        var observing: Job? = null // mutable by design: наблюдение за прежним днём заменяется новым
        var weekJob: Job? = null // mutable by design: неделя прежнего дня заменяется новой
        var musclesJob: Job? = null // mutable by design: карточки читаются один раз
        commands.collect { command ->
            when (command) {
                is ActivityCommand.Observe -> {
                    observing?.cancel()
                    observing = launch {
                        exercises.observeDay(command.day).collect { send(ActivityEvent.Internal.ExercisesLoaded(command.day, it)) }
                    }
                }

                is ActivityCommand.ObserveWeek -> {
                    weekJob?.cancel()
                    weekJob = launch {
                        val from = weekStart(command.day)
                        val to = from.plus(WEEK_DAYS - 1, kotlinx.datetime.DateTimeUnit.DAY)
                        exercises.observeRange(from, to).collect { send(ActivityEvent.Internal.WeekLoaded(command.day, it)) }
                    }
                    if (musclesJob == null) {
                        musclesJob = launch {
                            cards?.observeCards()?.collect { list ->
                                send(ActivityEvent.Internal.CardMusclesLoaded(list.filter { it.muscleGroup.isNotBlank() }.associate { it.id to it.muscleGroup }))
                            }
                        }
                    }
                }

                is ActivityCommand.ReadHealth -> launch {
                    send(ActivityEvent.Internal.HealthChecked(command.day, readHealth(command.day), bodyWeight()))
                }

                is ActivityCommand.Delete -> launch {
                    exercises.delete(command.id).onFailure { if (it is CancellationException) throw it }
                }
            }
        }
    }

    /** Вес из профиля на телефоне; без профиля оценка берёт средний вес. */
    private suspend fun bodyWeight(): Double? = try {
        userIdProvider?.getUserId()?.let { me -> profiles?.observeProfile(me)?.firstOrNull()?.weightKg }?.takeIf { it > 0.0 }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private suspend fun readHealth(day: LocalDate): HealthState {
        val gateway = health ?: return HealthState.Blocked(HealthAvailability.NOT_SUPPORTED)
        val availability = gateway.availability()
        if (availability != HealthAvailability.READY) return HealthState.Blocked(availability)
        return gateway.readDay(day).fold(
            onSuccess = { HealthState.Loaded(it) },
            onFailure = {
                if (it is CancellationException) throw it
                HealthState.Failed
            },
        )
    }
}

data class ExerciseUi(
    val id: ExerciseRecordId,
    val title: String,
    val subtitle: String,
    /** Карточка упражнения: по нажатию она открывается снова. */
    val cardId: dev.andre.nutritionist.domain.model.ExerciseCardId? = null,
)

/**
 * Кольцо нагрузки дня: доля сожжённых калорий (упражнения и активные калории) от дневной цели нагрузки,
 * шаги и число тренировок.
 */
data class ActivityRingUi(
    val progress: Float,
    val value: String,
    val label: String,
    val steps: String,
    val activeCalories: String,
    val workouts: String,
    /** «Сожжено 372 ккал». */
    val burnedLabel: String = "",
)

/** Столбик недели нагрузки: доля от максимума шкалы, подпись дня и значение. isToday — выбранный день. */
data class StrainDayUi(
    val label: String,
    val fraction: Float,
    val value: String,
    val isToday: Boolean,
    val day: LocalDate? = null,
    /** День ещё не наступил: столбик бледный и не нажимается. */
    val isFuture: Boolean = false,
)

/** Нагрузка на мышцы за неделю: «Ноги» → «8 подходов». */
data class MuscleLoadUi(val muscle: String, val label: String, val fraction: Float)

/** Что показать про Health Connect: нужная кнопка или сводка дня. */
sealed interface HealthUi {
    data object Hidden : HealthUi
    data class Connect(val message: String, val buttonLabel: String) : HealthUi

    /** Только пояснение, без кнопки. */
    data class Note(val message: String) : HealthUi
    data class Summary(val stepsLabel: String, val caloriesLabel: String, val workouts: List<String>) : HealthUi
}

data class ActivityUiState(
    val exercises: List<ExerciseUi> = emptyList(),
    /** «Упражнения: 250 ккал»; пусто, пока записей нет. */
    val totalLabel: String = "",
    val health: HealthUi = HealthUi.Hidden,
    val ring: ActivityRingUi = ActivityRingUi(0f, "0", "из 21", "—", "—", "0"),
    val week: List<StrainDayUi> = emptyList(),
    val muscles: List<MuscleLoadUi> = emptyList(),
    val isInstructionOpen: Boolean = false,
    val instruction: String = "",
    /** «Сегодня» или «Пн, 7 декабря». */
    val dayTitle: String = "Сегодня",
    /** Выбранный день. */
    val day: LocalDate? = null,
    /** Для календаря: выбранный день как полночь UTC. */
    val dayUtcMillis: Long? = null,
)

class ActivityUiStateMapper(
    private val today: () -> LocalDate = { kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date },
) : UiStateMapper<ActivityState, ActivityUiState> {
    override fun map(state: ActivityState): ActivityUiState = ActivityUiState(
        dayTitle = dayTitle(state.day),
        day = state.day,
        dayUtcMillis = state.day?.atStartOfDayIn(TimeZone.UTC)?.toEpochMilliseconds(),
        exercises = state.exercises.map {
            val sets = it.sets.takeIf { sets -> sets.isNotEmpty() }?.let { sets ->
                val heaviest = sets.maxOf { set -> set.weightKg }
                "${sets.size} подх." + if (heaviest > 0.0) " · до ${dev.andre.nutritionist.presentation.exercises.ExerciseLabels.weight(heaviest)}" else ""
            }
            ExerciseUi(
                it.id,
                it.name,
                listOfNotNull(sets, "${it.minutes} мин", it.caloriesBurned.takeIf { kcal -> kcal > 0 }?.let { kcal -> "$kcal ккал" })
                    .joinToString(" · "),
                it.cardId,
            )
        },
        ring = ring(state),
        week = week(state),
        muscles = muscles(state),
        totalLabel = state.exercises.sumOf { it.caloriesBurned }.takeIf { state.exercises.isNotEmpty() }
            ?.let { "Упражнения: сожжено $it ккал" }.orEmpty(),
        health = when (val health = state.health) {
            HealthState.Unknown -> HealthUi.Hidden
            HealthState.Failed -> HealthUi.Connect("Не удалось прочитать данные Health Connect", "Повторить")
            is HealthState.Blocked -> when (health.availability) {
                HealthAvailability.NOT_SUPPORTED ->
                    HealthUi.Note("Health Connect на этом телефоне недоступен. Записывайте упражнения кнопкой «+»")
                HealthAvailability.NEEDS_INSTALL ->
                    HealthUi.Connect("Установите приложение Health Connect от Google. Если Samsung Health или часы не передают в него данные, записывайте упражнения вручную", "Установить")
                HealthAvailability.NEEDS_SENSOR_PERMISSION ->
                    HealthUi.Connect("Шаги можно считать датчиком телефона, если шагомер или Samsung Health не передают их в Health Connect. Разрешите доступ к физической активности", "Разрешить")
                HealthAvailability.NEEDS_PERMISSION, HealthAvailability.READY ->
                    HealthUi.Connect("Разрешите читать шаги, активные калории и тренировки из Health Connect", "Подключить")
            }
            is HealthState.Loaded -> HealthUi.Summary(
                stepsLabel = when (health.activity.source) {
                    ActivitySource.HEALTH_CONNECT -> "Шаги: ${spaced(health.activity.steps)}"
                    ActivitySource.PHONE_SENSOR -> "Шаги (датчик телефона): ${spaced(health.activity.steps)}"
                },
                caloriesLabel = when {
                    health.activity.activeCalories > 0 -> "Активные калории: ${health.activity.activeCalories} ккал"
                    health.activity.steps > 0 -> "Активные калории: ≈ ${activeCalories(state, health.activity)} ккал, по шагам"
                    health.activity.source == ActivitySource.PHONE_SENSOR -> "Датчик телефона считает только шаги"
                    else -> "Активные калории: 0 ккал"
                },
                workouts = health.activity.workouts.map {
                    "${it.title} · ${it.minutes} мин" + if (it.caloriesBurned > 0) " · ${it.caloriesBurned} ккал" else ""
                },
            )
        },
        isInstructionOpen = state.isInstructionOpen,
        instruction = INSTRUCTION,
    )

    private fun ring(state: ActivityState): ActivityRingUi {
        val loaded = (state.health as? HealthState.Loaded)?.activity
        val active = loaded?.let { activeCalories(state, it) } ?: 0
        val burned = state.exercises.sumOf { it.caloriesBurned } + active
        val strain = dev.andre.nutritionist.domain.usecase.WorkoutStats.strain(burned)
        return ActivityRingUi(
            progress = (strain / dev.andre.nutritionist.domain.usecase.WorkoutStats.MAX_STRAIN).toFloat(),
            value = strain.toString().replace('.', ','),
            label = "из 21",
            burnedLabel = "Сожжено $burned ккал",
            steps = loaded?.let { spaced(it.steps) } ?: "—",
            activeCalories = when {
                loaded == null -> "—"
                loaded.activeCalories > 0 -> loaded.activeCalories.toString()
                // Оценка по шагам и весу из профиля: Health Connect активных калорий не дал.
                loaded.steps > 0 -> "≈ $active"
                loaded.source == ActivitySource.HEALTH_CONNECT -> "0"
                else -> "—"
            },
            workouts = (state.exercises.size + (loaded?.workouts?.size ?: 0)).toString(),
        )
    }

    private fun week(state: ActivityState): List<StrainDayUi> {
        val selected = state.day ?: return emptyList()
        val now = today()
        val loaded = (state.health as? HealthState.Loaded)?.activity
        val monday = weekStart(selected)
        return (0 until WEEK_DAYS).map { shift ->
            val day = monday.plus(shift, kotlinx.datetime.DateTimeUnit.DAY)
            val records = if (day == selected) state.exercises else state.week.filter { it.day == day }
            val burned = records.sumOf { it.caloriesBurned } + if (day == selected) loaded?.let { activeCalories(state, it) } ?: 0 else 0
            val strain = dev.andre.nutritionist.domain.usecase.WorkoutStats.strain(burned)
            StrainDayUi(
                label = DAY_LETTERS[day.dayOfWeek.ordinal],
                fraction = (strain / dev.andre.nutritionist.domain.usecase.WorkoutStats.MAX_STRAIN).toFloat(),
                value = if (day > now) "" else strain.toString().replace('.', ','),
                isToday = day == selected,
                day = day,
                isFuture = day > now,
            )
        }
    }

    /** Активные калории дня: из Health Connect, а если их там нет — оценка по шагам и весу. */
    private fun activeCalories(state: ActivityState, activity: DayActivity): Int =
        activity.activeCalories.takeIf { it > 0 } ?: dev.andre.nutritionist.domain.usecase.WorkoutCalculator.stepsCalories(
            activity.steps,
            state.bodyWeightKg ?: dev.andre.nutritionist.domain.usecase.WorkoutCalculator.DEFAULT_BODY_WEIGHT_KG,
        )

    private fun dayTitle(day: LocalDate?): String {
        val now = today()
        return when (day) {
            null, now -> "Сегодня"
            now.minus(1, kotlinx.datetime.DateTimeUnit.DAY) -> "Вчера"
            else -> "${DAY_LETTERS[day.dayOfWeek.ordinal]}, ${day.day} ${MONTHS[day.month.ordinal]}" +
                if (day.year != now.year) " ${day.year}" else ""
        }
    }

    private fun muscles(state: ActivityState): List<MuscleLoadUi> {
        val records = (state.week.filter { it.day != state.day } + state.exercises)
        val sets = records.mapNotNull { record ->
            val muscle = record.cardId?.let(state.cardMuscles::get) ?: return@mapNotNull null
            muscle to record.sets.size.coerceAtLeast(1)
        }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
        val max = sets.values.maxOrNull() ?: return emptyList()
        return sets.entries.sortedByDescending { it.value }.map { (muscle, count) ->
            MuscleLoadUi(muscle, "$count ${setsWord(count)}", count.toFloat() / max)
        }
    }

    private fun setsWord(count: Int): String = when {
        count % 100 in 11..14 -> "подходов"
        count % 10 == 1 -> "подход"
        count % 10 in 2..4 -> "подхода"
        else -> "подходов"
    }

    /** 12345 -> «12 345». */
    private fun spaced(value: Long): String =
        value.toString().reversed().chunked(GROUP).joinToString(" ").reversed()

    private companion object {
        const val GROUP = 3

        /** Полное кольцо — 600 ккал движения за день: заметная, но достижимая нагрузка. */
        const val DAILY_LOAD_KCAL = 600
        val DAY_LETTERS = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
        val MONTHS = listOf(
            "января", "февраля", "марта", "апреля", "мая", "июня",
            "июля", "августа", "сентября", "октября", "ноября", "декабря",
        )
        const val INSTRUCTION = "1. Нажмите «+», выберите упражнение в каталоге и запишите подходы или минуты. " +
            "Нужного нет — создайте своё кнопкой «+» в поиске каталога.\n" +
            "2. Шаги, активные калории и тренировки приложение берёт из Health Connect: туда пишут шагомеры, часы и " +
            "Samsung Health. В Samsung Health включите это в настройках: «Health Connect» → разрешить запись шагов " +
            "и упражнений. Если шагов в Health Connect нет, их считает датчик самого телефона: с включения телефона " +
            "или с первого открытия приложения за день. Если активных калорий нет, они оцениваются по шагам и весу " +
            "из профиля (≈, по шагам).\n" +
            "3. Калории из упражнений добавляются к норме дня: при цели «поддержание» и «набор» весь расход, при похудении " +
            "половина, чтобы не съедать дефицит (расход по часам обычно завышен). Данные Health Connect только показываются и в " +
            "норму не входят. Всё хранится на этом телефоне."
    }
}
