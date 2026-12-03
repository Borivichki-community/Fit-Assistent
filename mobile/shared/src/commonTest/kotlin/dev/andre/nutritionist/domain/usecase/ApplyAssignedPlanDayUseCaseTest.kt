package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentStatus
import dev.andre.nutritionist.fake.FakeCoachPlanRepository
import dev.andre.nutritionist.fake.FakeDiaryRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import dev.andre.nutritionist.fake.planAssignment
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class ApplyAssignedPlanDayUseCaseTest {
    private val diary = FakeDiaryRepository()
    private val coachPlans = FakeCoachPlanRepository()
    private val now = Instant.parse("2026-12-01T08:00:00Z")
    private val apply = ApplyAssignedPlanDayUseCase(
        applyDay = ApplyMealPlanDayToDiaryUseCase(diary, TestCoroutineDispatchers()),
        coachPlans = coachPlans,
        clock = object : Clock {
            override fun now(): Instant = now
        },
        timeZone = { TimeZone.UTC },
    )

    @Test
    fun `puts the dishes of the matching day at noon and remembers the day`() = runTest {
        val assignment = planAssignment()
        coachPlans.stored.value = listOf(assignment)

        val records = apply(assignment, LocalDate(2026, 12, 2)).getOrThrow()

        assertEquals(listOf("Творог 2"), records.map { it.nameSnapshot })
        assertEquals(Instant.parse("2026-12-02T12:00:00Z"), records.single().recordedAt)
        assertEquals(setOf(2), coachPlans.stored.value.single().appliedDays)
    }

    @Test
    fun `refuses a day that is already in the diary`() = runTest {
        val assignment = planAssignment().copy(appliedDays = setOf(1))

        assertTrue(apply(assignment, LocalDate(2026, 12, 1)).isFailure)
        assertEquals(0, diary.addEntryCallCount)
    }

    @Test
    fun `refuses dates outside the plan and plans that cannot be used`() = runTest {
        val refused: List<Pair<PlanAssignment, LocalDate>> = listOf(
            planAssignment() to LocalDate(2026, 11, 30),
            planAssignment() to LocalDate(2026, 12, 3),
            planAssignment(status = PlanAssignmentStatus.PROPOSED) to LocalDate(2026, 12, 1),
            planAssignment().copy(hasAccess = false) to LocalDate(2026, 12, 1),
            planAssignment().copy(accessExpiresAt = now) to LocalDate(2026, 12, 1),
        )

        refused.forEach { (assignment, date) -> assertTrue(apply(assignment, date).isFailure) }
        assertEquals(0, diary.addEntryCallCount)
    }
}
