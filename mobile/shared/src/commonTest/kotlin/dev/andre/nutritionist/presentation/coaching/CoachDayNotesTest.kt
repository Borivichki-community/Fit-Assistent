package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.CoachDayNote
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class CoachDayNotesTest {

    private val monday = LocalDate(2026, 11, 30)
    private val link = CoachStudentLink(
        id = CoachLinkId("link"),
        coachId = UserId("coach"),
        studentId = UserId("client"),
        status = CoachLinkStatus.ACTIVE,
    )

    @Test
    fun `comment and approval are kept with the selected day`() {
        val update = ClientDiaryUpdate()
        val state = ClientDiaryState(selectedDate = monday, client = ClientSummary(link = link))

        val sent = update.update(
            state.copy(note = ClientDiaryState.NoteEditor(text = "Мало белка")),
            ClientDiaryEvent.Ui.SendNote,
        )
        val command = sent.commands.single() as ClientDiaryCommand.SendFeedback
        assertEquals(monday, command.day)

        val commented = requireNotNull(
            update.update(state, ClientDiaryEvent.Internal.FeedbackSent("Мало белка", false, monday)).state,
        )
        val approved = requireNotNull(
            update.update(commented, ClientDiaryEvent.Internal.FeedbackSent("План одобрен", true, monday)).state,
        )

        assertEquals(CoachDayNote(monday, "Мало белка", approved = true), approved.dayNotes[monday])
    }

    @Test
    fun `client sees notes with their dates newest first`() {
        val state = StudentCoachingState(
            links = listOf(link),
            dayNotes = mapOf(
                link.id to listOf(
                    CoachDayNote(monday, approved = true),
                    CoachDayNote(LocalDate(2026, 12, 1), comment = "Добавьте овощи"),
                ),
            ),
            content = StudentCoachingState.Content.Loaded,
        )

        val shown = StudentCoachingUiStateMapper().map(state).content as StudentCoachingUiState.Content.Success

        assertEquals(
            listOf("1 декабря · Добавьте овощи", "30 ноября · одобрен"),
            shown.activeCoaches.single().dayNotes,
        )
    }
}
