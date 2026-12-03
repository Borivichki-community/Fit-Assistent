package dev.andre.nutritionist.presentation.assignedplans

import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.PlanAssignmentStatus
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.planAssignment
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

class AssignedPlansFlowTest {

    private val update = AssignedPlansUpdate()
    private val today = LocalDate(2026, 12, 2)
    private val mapper = AssignedPlansUiStateMapper(
        now = { Instant.parse("2026-12-02T10:00:00Z") },
        timeZone = { TimeZone.UTC },
    )
    private val id = PlanAssignmentId("assignment-1")

    private fun loaded(vararg assignments: dev.andre.nutritionist.domain.model.PlanAssignment) = AssignedPlansState(
        userId = UserId("student-1"),
        today = today,
        assignments = assignments.toList(),
        content = AssignedPlansState.Content.Loaded,
    )

    @Test
    fun `accepting uses the chosen start date and never one in the past`() {
        val proposal = planAssignment(status = PlanAssignmentStatus.PROPOSED, startDate = LocalDate(2026, 11, 1))
        val state = loaded(proposal)

        // Пожелание тренера уже прошло: по умолчанию старт сегодня.
        assertEquals(
            listOf(AssignedPlansCommand.Answer(state.userId, id, true, today)),
            update.update(state, AssignedPlansEvent.Ui.AcceptClicked(id)).commands,
        )
        val past = update.update(state, AssignedPlansEvent.Ui.StartDatePicked(id, utc("2026-12-01")))
        assertNull(past.state)
        val picked = update.update(state, AssignedPlansEvent.Ui.StartDatePicked(id, utc("2026-12-07")))
        val chosen = requireNotNull(picked.state)
        assertEquals(
            listOf(AssignedPlansCommand.Answer(state.userId, id, true, LocalDate(2026, 12, 7))),
            update.update(chosen, AssignedPlansEvent.Ui.AcceptClicked(id)).commands,
        )
        assertEquals(
            listOf(AssignedPlansCommand.Answer(state.userId, id, false, null)),
            update.update(state, AssignedPlansEvent.Ui.DeclineClicked(id)).commands,
        )
    }

    @Test
    fun `an accepted plan offers today's day and puts the chosen one on its date`() {
        val accepted = planAssignment(startDate = LocalDate(2026, 12, 1))
        val state = loaded(accepted)

        val ui = assertIs<AssignedPlansUiState.Content.Success>(mapper.map(state).content).accepted.single()
        assertEquals(listOf(false, true), ui.days.map { it.isSelected })
        assertEquals("Добавить в дневник на 2 декабря", ui.applyLabel)
        assertTrue(ui.canApply)

        val first = requireNotNull(update.update(state, AssignedPlansEvent.Ui.DaySelected(id, 1)).state)
        assertEquals(
            listOf(AssignedPlansCommand.Apply(accepted, LocalDate(2026, 12, 1), 1)),
            update.update(first, AssignedPlansEvent.Ui.ApplyClicked(id)).commands,
        )

        // После добавления остаётся выбранным тот же день, а не сегодняшний.
        val done = update.update(
            first.copy(busy = setOf(id)),
            AssignedPlansEvent.Internal.Applied(id = id, day = 1, dishes = 1),
        )
        assertEquals(mapOf(id to 1), requireNotNull(done.state).selectedDays)
    }

    @Test
    fun `an applied or expired day cannot be added again`() {
        val applied = planAssignment(startDate = LocalDate(2026, 12, 1)).copy(appliedDays = setOf(2))
        val state = loaded(applied)

        assertTrue(update.update(state, AssignedPlansEvent.Ui.ApplyClicked(id)).commands.isEmpty())
        val ui = assertIs<AssignedPlansUiState.Content.Success>(mapper.map(state).content).accepted.single()
        assertFalse(ui.canApply)
        assertEquals("День 2 уже в дневнике", ui.applyLabel)

        val expired = loaded(planAssignment().copy(accessExpiresAt = Instant.parse("2026-12-02T09:00:00Z")))
        val expiredUi = assertIs<AssignedPlansUiState.Content.Success>(mapper.map(expired).content).accepted.single()
        assertFalse(expiredUi.canApply)
        assertEquals("Доступ закрыт", expiredUi.accessLabel)
    }

    private fun utc(date: String): Long = Instant.parse("${date}T00:00:00Z").toEpochMilliseconds()
}
