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
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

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
    val health: HealthState = HealthState.Unknown,
    val editor: Editor? = null,
    val isInstructionOpen: Boolean = false,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data object Ready : Content
    }

    /** Окно добавления упражнения: введённый текст полей. */
    data class Editor(
        val name: String = "",
        val minutes: String = "",
        val calories: String = "",
        val error: String? = null,
        val isSaving: Boolean = false,
    )
}

enum class EditorField { NAME, MINUTES, CALORIES }

sealed interface ActivityEvent {
    sealed interface Ui : ActivityEvent {
        /** Выбранный в дневнике день, полночь по часовому поясу устройства. */
        data class DayChanged(val dateEpochMs: Long) : Ui
        data object AddClicked : Ui
        data class FieldChanged(val field: EditorField, val text: String) : Ui
        data object SaveClicked : Ui
        data object EditorDismissed : Ui
        data class DeleteClicked(val id: ExerciseRecordId) : Ui
        data object InstructionToggled : Ui
        data object ConnectHealthClicked : Ui

        /** Человек ответил на запрос разрешений Health Connect. */
        data object HealthPermissionAnswered : Ui
    }

    sealed interface Internal : ActivityEvent {
        data class ExercisesLoaded(val day: LocalDate, val exercises: List<ExerciseRecord>) : Internal
        data class HealthChecked(val day: LocalDate, val health: HealthState) : Internal
        data object Saved : Internal
        data object SaveFailed : Internal
    }
}

sealed interface ActivityCommand {
    data class Observe(val day: LocalDate) : ActivityCommand
    data class ReadHealth(val day: LocalDate) : ActivityCommand
    data class Save(val record: ExerciseRecord) : ActivityCommand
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
            is ActivityEvent.Ui.DayChanged -> {
                val day = Instant.fromEpochMilliseconds(event.dateEpochMs).toLocalDateTime(timeZone()).date
                if (day == state.day) return
                state { copy(day = day, exercises = emptyList(), health = HealthState.Unknown, content = ActivityState.Content.Loading) }
                commands(ActivityCommand.Observe(day), ActivityCommand.ReadHealth(day))
            }

            ActivityEvent.Ui.AddClicked -> if (state.day != null) state { copy(editor = ActivityState.Editor()) }

            is ActivityEvent.Ui.FieldChanged -> {
                val editor = state.editor ?: return
                if (editor.isSaving) return
                state {
                    copy(
                        editor = when (event.field) {
                            EditorField.NAME -> editor.copy(name = event.text.take(MAX_NAME), error = null)
                            EditorField.MINUTES -> editor.copy(minutes = event.text.filter(Char::isDigit).take(MAX_DIGITS), error = null)
                            EditorField.CALORIES -> editor.copy(calories = event.text.filter(Char::isDigit).take(MAX_DIGITS), error = null)
                        },
                    )
                }
            }

            ActivityEvent.Ui.SaveClicked -> {
                val editor = state.editor ?: return
                val day = state.day ?: return
                if (editor.isSaving) return
                val minutes = editor.minutes.toIntOrNull()
                val calories = editor.calories.toIntOrNull() ?: 0
                when {
                    editor.name.isBlank() -> state { copy(editor = editor.copy(error = "Укажите, что вы делали")) }
                    minutes == null || minutes !in 1..MAX_MINUTES ->
                        state { copy(editor = editor.copy(error = "Сколько минут: от 1 до $MAX_MINUTES")) }
                    calories !in 0..MAX_CALORIES ->
                        state { copy(editor = editor.copy(error = "Калории: от 0 до $MAX_CALORIES")) }
                    else -> {
                        state { copy(editor = editor.copy(isSaving = true, error = null)) }
                        commands(
                            ActivityCommand.Save(
                                ExerciseRecord(ExerciseRecordId.generate(), day, editor.name.trim(), minutes, calories),
                            ),
                        )
                    }
                }
            }

            ActivityEvent.Ui.EditorDismissed -> if (state.editor?.isSaving != true) state { copy(editor = null) }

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

            is ActivityEvent.Internal.HealthChecked -> if (event.day == state.day) state { copy(health = event.health) }

            ActivityEvent.Internal.Saved -> state { copy(editor = null) }

            ActivityEvent.Internal.SaveFailed -> {
                state { copy(editor = editor?.copy(isSaving = false, error = "Не удалось сохранить")) }
                news(ActivityNews.ShowMessage("Не удалось сохранить упражнение"))
            }
        }
    }

    private companion object {
        const val MAX_NAME = 80
        const val MAX_DIGITS = 4
        const val MAX_MINUTES = 1440
        const val MAX_CALORIES = 5000
    }
}

class ActivityCommandsFlowHandler(
    private val exercises: ExerciseRepository,
    private val health: HealthActivityGateway? = null,
) : CommandsFlowHandler<ActivityCommand, ActivityEvent> {

    override fun handle(commands: Flow<ActivityCommand>): Flow<ActivityEvent> = channelFlow {
        var observing: Job? = null // mutable by design: наблюдение за прежним днём заменяется новым
        commands.collect { command ->
            when (command) {
                is ActivityCommand.Observe -> {
                    observing?.cancel()
                    observing = launch {
                        exercises.observeDay(command.day).collect { send(ActivityEvent.Internal.ExercisesLoaded(command.day, it)) }
                    }
                }

                is ActivityCommand.ReadHealth -> launch { send(ActivityEvent.Internal.HealthChecked(command.day, readHealth(command.day))) }

                is ActivityCommand.Save -> launch {
                    send(
                        exercises.save(command.record).fold(
                            onSuccess = { ActivityEvent.Internal.Saved },
                            onFailure = {
                                if (it is CancellationException) throw it
                                ActivityEvent.Internal.SaveFailed
                            },
                        ),
                    )
                }

                is ActivityCommand.Delete -> launch {
                    exercises.delete(command.id).onFailure { if (it is CancellationException) throw it }
                }
            }
        }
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

data class ExerciseUi(val id: ExerciseRecordId, val title: String, val subtitle: String)

data class ExerciseEditorUi(
    val name: String,
    val minutes: String,
    val calories: String,
    val error: String?,
    val canEdit: Boolean,
)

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
    val editor: ExerciseEditorUi? = null,
    val isInstructionOpen: Boolean = false,
    val instruction: String = "",
)

class ActivityUiStateMapper : UiStateMapper<ActivityState, ActivityUiState> {
    override fun map(state: ActivityState): ActivityUiState = ActivityUiState(
        exercises = state.exercises.map {
            ExerciseUi(it.id, it.name, "${it.minutes} мин" + if (it.caloriesBurned > 0) " · ${it.caloriesBurned} ккал" else "")
        },
        totalLabel = state.exercises.sumOf { it.caloriesBurned }.takeIf { state.exercises.isNotEmpty() }
            ?.let { "Упражнения: сожжено $it ккал" }.orEmpty(),
        health = when (val health = state.health) {
            HealthState.Unknown -> HealthUi.Hidden
            HealthState.Failed -> HealthUi.Connect("Не удалось прочитать данные Health Connect", "Повторить")
            is HealthState.Blocked -> when (health.availability) {
                HealthAvailability.NOT_SUPPORTED ->
                    HealthUi.Note("Health Connect на этом телефоне недоступен. Записывайте упражнения вручную кнопкой «+»")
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
                caloriesLabel = when (health.activity.source) {
                    ActivitySource.HEALTH_CONNECT -> "Активные калории: ${health.activity.activeCalories} ккал"
                    ActivitySource.PHONE_SENSOR -> "Датчик телефона считает только шаги"
                },
                workouts = health.activity.workouts.map {
                    "${it.title} · ${it.minutes} мин" + if (it.caloriesBurned > 0) " · ${it.caloriesBurned} ккал" else ""
                },
            )
        },
        editor = state.editor?.let {
            ExerciseEditorUi(it.name, it.minutes, it.calories, it.error, canEdit = !it.isSaving)
        },
        isInstructionOpen = state.isInstructionOpen,
        instruction = INSTRUCTION,
    )

    /** 12345 -> «12 345». */
    private fun spaced(value: Long): String =
        value.toString().reversed().chunked(GROUP).joinToString(" ").reversed()

    private companion object {
        const val GROUP = 3
        const val INSTRUCTION = "1. Нажмите «+» и запишите, что делали: название, минуты и сколько калорий потратили " +
            "(если не знаете, оставьте 0).\n" +
            "2. Шаги, активные калории и тренировки приложение берёт из Health Connect: туда пишут шагомеры, часы и " +
            "Samsung Health. В Samsung Health включите это в настройках: «Health Connect» → разрешить запись шагов " +
            "и упражнений. Если шагов в Health Connect нет, их считает датчик самого телефона: с включения телефона " +
            "или с первого открытия приложения за день.\n" +
            "3. Калории из упражнений добавляются к норме дня: при цели «поддержание» и «набор» весь расход, при похудении " +
            "половина, чтобы не съедать дефицит (расход по часам обычно завышен). Данные Health Connect только показываются и в " +
            "норму не входят. Всё хранится на этом телефоне."
    }
}
