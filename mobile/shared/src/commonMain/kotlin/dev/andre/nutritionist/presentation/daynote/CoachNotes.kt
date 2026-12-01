package dev.andre.nutritionist.presentation.daynote

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.CoachDayNote
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlin.time.Duration.Companion.seconds

/** Замечание одного тренера о дне. */
data class CoachNote(
    val linkId: CoachLinkId,
    /** null — имя тренера получить не удалось. */
    val coachName: String?,
    val note: CoachDayNote,
)

/** Замечания тренеров в дневнике самого клиента. */
data class CoachNotesState(
    val userId: UserId = UserId(""),
    val date: LocalDate = LocalDate(1970, 1, 1),
    /** Понедельник недели, замечания которой запрошены. */
    val week: LocalDate? = null,
    val notes: List<CoachNote> = emptyList(),
)

sealed interface CoachNotesEvent {
    sealed interface Ui : CoachNotesEvent {
        /** Дневник показан: замечания запрашиваются заново. */
        data class Opened(val userId: UserId, val dateEpochMs: Long) : Ui
        data class DateSelected(val dateEpochMs: Long) : Ui
    }

    sealed interface Internal : CoachNotesEvent {
        data class Loaded(val userId: UserId, val week: LocalDate, val notes: List<CoachNote>) : Internal
    }
}

sealed interface CoachNotesCommand {
    data class Load(val userId: UserId, val week: LocalDate) : CoachNotesCommand
}

class CoachNotesUpdate(
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : DslUpdate<CoachNotesState, CoachNotesEvent, CoachNotesCommand, Nothing>() {

    override fun NextBuilder<CoachNotesState, CoachNotesCommand, Nothing>.update(event: CoachNotesEvent) {
        when (event) {
            is CoachNotesEvent.Ui.Opened -> {
                val date = date(event.dateEpochMs)
                val week = DateFormatter.mondayOf(date)
                state {
                    val kept = if (userId == event.userId && this.week == week) notes else emptyList()
                    CoachNotesState(event.userId, date, week, kept)
                }
                commands(CoachNotesCommand.Load(event.userId, week))
            }

            is CoachNotesEvent.Ui.DateSelected -> {
                // Пока пользователь неизвестен, спрашивать нечего: первым приходит Opened.
                if (state.week == null) return
                val date = date(event.dateEpochMs)
                val week = DateFormatter.mondayOf(date)
                if (week == state.week) {
                    state { copy(date = date) }
                } else {
                    state { copy(date = date, week = week, notes = emptyList()) }
                    commands(CoachNotesCommand.Load(state.userId, week))
                }
            }

            is CoachNotesEvent.Internal.Loaded -> if (event.userId == state.userId && event.week == state.week) {
                state { copy(notes = event.notes) }
            }
        }
    }

    private fun date(epochMs: Long): LocalDate =
        Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone()).date
}

class CoachNotesCommandsFlowHandler(
    private val coachingRepository: CoachingRepository,
    private val socialRepository: SocialRepository,
) : CommandsFlowHandler<CoachNotesCommand, CoachNotesEvent> {

    override fun handle(commands: Flow<CoachNotesCommand>): Flow<CoachNotesEvent> = channelFlow {
        var loading: Job? = null // mutable by design: прежняя неделя больше не нужна
        var lastLoad: Pair<CoachNotesCommand.Load, TimeMark>? = null // mutable by design: пауза между повторами
        commands.collect { command ->
            when (command) {
                is CoachNotesCommand.Load -> {
                    // Дневник открывается при каждом переключении вкладок: те же замечания не запрашиваем чаще раза в минуту.
                    val recent = lastLoad?.takeIf { (previous, mark) -> previous == command && mark.elapsedNow() < REFRESH_PAUSE }
                    if (recent != null) return@collect
                    loading?.cancel()
                    lastLoad = command to TimeSource.Monotonic.markNow()
                    loading = launch {
                        val event = load(command)
                        if (event == null) lastLoad = null else send(event)
                    }
                }
            }
        }
    }

    /** null — узнать замечания не вышло: показанное остаётся, об ошибке дневник не сообщает. */
    private suspend fun load(command: CoachNotesCommand.Load): CoachNotesEvent? {
        val links = coachingRepository.getCoachLinks().valueOrNull()
            ?.filter { it.studentId == command.userId && it.status == CoachLinkStatus.ACTIVE }
            ?: return null
        val sunday = DateFormatter.addDays(command.week, LAST_DAY_OFFSET)
        val found = links.map { link ->
            link to coachingRepository.getDayNotes(link.id, command.week, sunday).valueOrNull().orEmpty()
        }.filter { (_, notes) -> notes.isNotEmpty() }
        // Имя тренера — украшение: без него замечание всё равно показывается.
        val names = if (found.isEmpty()) {
            emptyMap()
        } else {
            socialRepository.getPublicProfiles(found.map { (link, _) -> link.coachId }).valueOrNull().orEmpty()
                .filter { it.displayName.isNotBlank() }
                .associate { it.userId to it.displayName }
        }
        return CoachNotesEvent.Internal.Loaded(
            command.userId,
            command.week,
            found.flatMap { (link, notes) -> notes.map { CoachNote(link.id, names[link.coachId], it) } },
        )
    }

    private fun <T> Result<T>.valueOrNull(): T? {
        exceptionOrNull()?.let { if (it is CancellationException) throw it }
        return getOrNull()
    }

    private companion object {
        const val LAST_DAY_OFFSET = 6
        val REFRESH_PAUSE = 60.seconds
    }
}

data class CoachNoteUi(
    val key: String,
    val title: String,
    val isApproved: Boolean,
    val comment: String?,
)

data class CoachNotesUiState(val notes: List<CoachNoteUi> = emptyList())

class CoachNotesUiStateMapper : UiStateMapper<CoachNotesState, CoachNotesUiState> {
    override fun map(state: CoachNotesState): CoachNotesUiState = CoachNotesUiState(
        state.notes
            .filter { it.note.date == state.date && (it.note.approved || it.note.comment.isNotBlank()) }
            .map { note ->
                CoachNoteUi(
                    key = note.linkId.raw,
                    title = note.coachName?.let { "Тренер $it" } ?: "Тренер",
                    isApproved = note.note.approved,
                    comment = note.note.comment.takeIf { it.isNotBlank() },
                )
            },
    )
}
