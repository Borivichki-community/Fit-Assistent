package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.AccessMode
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.PlanAssignmentStatus
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AssignPlanDaysTest {

    private val coach = UserId("coach")
    private val client = UserId("anna")
    private val today = LocalDate(2026, 12, 1)
    private val plan = MealPlanTemplate(
        id = MealPlanTemplateId("plan"),
        authorId = coach,
        title = "Три дня",
        durationDays = 3,
        accessMode = AccessMode.COACH_ASSIGNED,
    )
    private val update = ClientDiaryUpdate()
    private val mapper = ClientDiaryUiStateMapper { TimeZone.UTC }
    private val opened = ClientDiaryState(
        coachId = coach,
        studentId = client,
        today = today,
        selectedDate = today,
        client = ClientSummary(
            link = CoachStudentLink(CoachLinkId("link"), coach, client, CoachLinkStatus.ACTIVE),
            plans = listOf(plan),
        ),
        assignSheet = ClientDiaryState.AssignSheet(selectedPlanId = plan.id, startDate = today),
    )

    private fun after(state: ClientDiaryState, vararg events: ClientDiaryEvent): ClientDiaryState =
        events.fold(state) { current, event -> update.update(current, event).state ?: current }

    private fun day(number: Int) = LocalDate(2026, 12, number)

    @Test
    fun pickedDatesAreSentAsDaysAfterTheFirstOne() {
        val chosen = after(
            opened,
            ClientDiaryEvent.Ui.OpenAssignCalendar,
            ClientDiaryEvent.Ui.AssignDateToggled(day(8)),
            ClientDiaryEvent.Ui.AssignDateToggled(day(3)),
            ClientDiaryEvent.Ui.AssignDateToggled(day(5)),
            ClientDiaryEvent.Ui.AssignDatesConfirmed,
        )

        val sheet = requireNotNull(chosen.assignSheet)
        assertEquals(listOf(day(3), day(5), day(8)), sheet.dates)
        assertEquals(day(3), sheet.startDate)
        assertNull(sheet.calendar)
        assertEquals("Дни: 3 дек, 5 дек, 8 дек", requireNotNull(mapper.map(chosen).assignSheet).startDateLabel)
        val command = update.update(chosen, ClientDiaryEvent.Ui.SendAssignment).commands.single()
        assertEquals(listOf(0, 2, 5), assertIs<ClientDiaryCommand.Assign>(command).dayOffsets)
    }

    @Test
    fun calendarTakesExactlyAsManyDatesAsThePlanHasDays() {
        val twoPicked = after(
            opened,
            ClientDiaryEvent.Ui.OpenAssignCalendar,
            // Прошедшая дата не выбирается.
            ClientDiaryEvent.Ui.AssignDateToggled(LocalDate(2026, 11, 30)),
            ClientDiaryEvent.Ui.AssignDateToggled(day(2)),
            ClientDiaryEvent.Ui.AssignDateToggled(day(4)),
            ClientDiaryEvent.Ui.AssignDatesConfirmed,
        )

        val calendar = requireNotNull(requireNotNull(mapper.map(twoPicked).assignSheet).calendar)
        assertEquals("Выбрано дат: 2 из 3", calendar.counterLabel)
        assertTrue(!calendar.canConfirm)

        val full = after(
            twoPicked,
            ClientDiaryEvent.Ui.AssignDateToggled(day(6)),
            ClientDiaryEvent.Ui.AssignDateToggled(day(7)),
        )
        assertEquals(setOf(day(2), day(4), day(6)), full.assignSheet?.calendar?.selected)
    }

    @Test
    fun withoutPickedDatesTheDaysStayConsecutive() {
        val command = update.update(opened, ClientDiaryEvent.Ui.SendAssignment).commands.single()

        assertTrue(assertIs<ClientDiaryCommand.Assign>(command).dayOffsets.isEmpty())
    }

    @Test
    fun planDaysFallOnTheChosenDates() {
        val assignment = PlanAssignment(
            id = PlanAssignmentId("assignment"),
            linkId = CoachLinkId("link"),
            coachId = coach,
            studentId = client,
            status = PlanAssignmentStatus.ACCEPTED,
            plan = plan,
            startDate = day(3),
            dayOffsets = listOf(0, 2, 5),
        )

        assertEquals(listOf(1, null, 2, null, null, 3, null), (3..9).map { assignment.dayNumberOn(day(it)) })
        assertEquals(day(8), assignment.dateOfDay(day(3), 3))
        // Старт перенесён — промежутки те же.
        assertEquals(day(12), assignment.dateOfDay(day(10), 2))
        assertEquals(3, assignment.copy(dayOffsets = emptyList()).dayNumberOn(day(5)))
        // День, добавленный в план позже, идёт за последним выбранным.
        assertEquals(4, assignment.copy(plan = plan.copy(durationDays = 4)).dayNumberOn(day(9)))
    }
}
