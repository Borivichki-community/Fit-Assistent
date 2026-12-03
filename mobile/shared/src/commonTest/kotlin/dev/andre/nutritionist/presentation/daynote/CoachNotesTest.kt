package dev.andre.nutritionist.presentation.daynote

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.CoachDayNote
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.FakeCoachingRepository
import dev.andre.nutritionist.fake.FakeSocialRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

class CoachNotesTest {

    private val me = UserId("me")
    private val monday = LocalDate(2026, 11, 23)
    private val wednesday = LocalDate(2026, 11, 25)
    private val update = CoachNotesUpdate(timeZone = { TimeZone.UTC })
    private val mapper = CoachNotesUiStateMapper()
    private val link = CoachStudentLink(CoachLinkId("a"), UserId("coach"), me, CoachLinkStatus.ACTIVE)

    private fun millis(date: LocalDate) = date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

    @Test
    fun openingLoadsTheWeekAndAnotherDayOfItAsksNothing() {
        val opened = update.update(CoachNotesState(), CoachNotesEvent.Ui.Opened(me, millis(wednesday)))
        assertEquals(CoachNotesCommand.Load(me, monday), opened.commands.single())

        val state = requireNotNull(opened.state)
        assertTrue(update.update(state, CoachNotesEvent.Ui.DateSelected(millis(monday))).commands.isEmpty())
        val next = update.update(state, CoachNotesEvent.Ui.DateSelected(millis(LocalDate(2026, 12, 1))))
        assertEquals(CoachNotesCommand.Load(me, LocalDate(2026, 11, 30)), next.commands.single())
    }

    @Test
    fun dateBeforeTheUserIsKnownAsksNothing() {
        val next = update.update(CoachNotesState(), CoachNotesEvent.Ui.DateSelected(millis(monday)))

        assertTrue(next.commands.isEmpty())
    }

    @Test
    fun onlyNotesOfTheSelectedDayAreShown() {
        val notes = listOf(
            CoachNote(link.id, "Анна", CoachDayNote(monday, "Мало белка")),
            CoachNote(link.id, null, CoachDayNote(wednesday, approved = true)),
        )
        val state = CoachNotesState(me, monday, monday, notes)

        assertEquals(
            listOf(CoachNoteUi("a", "Тренер Анна", isApproved = false, comment = "Мало белка")),
            mapper.map(state).notes,
        )
        assertEquals(
            listOf(CoachNoteUi("a", "Тренер", isApproved = true, comment = null)),
            mapper.map(state.copy(date = wednesday)).notes,
        )
    }

    @Test
    fun handlerAsksOnlyOwnActiveCoachesAndStaysSilentOnFailure() = runTest {
        val coaching = FakeCoachingRepository()
        val asCoach = CoachStudentLink(CoachLinkId("b"), me, UserId("client"), CoachLinkStatus.ACTIVE)
        coaching.links.addAll(listOf(link, asCoach))
        coaching.dayNotes[link.id] = listOf(CoachDayNote(monday, "Мало белка"))
        coaching.dayNotes[asCoach.id] = listOf(CoachDayNote(monday, "Не своё"))
        val handler = CoachNotesCommandsFlowHandler(coaching, FakeSocialRepository())
        val command = CoachNotesCommand.Load(me, monday)

        val loaded = handler.handle(flowOf(command)).toList().single() as CoachNotesEvent.Internal.Loaded
        assertEquals(listOf("Мало белка"), loaded.notes.map { it.note.comment })

        coaching.errorToThrow = DomainError.NetworkUnavailable("offline")
        assertTrue(handler.handle(flowOf(command)).toList().isEmpty())
    }
}
