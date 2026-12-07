package dev.andre.nutritionist.fake

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.MealPlanDay
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.PlanAssignmentStatus
import dev.andre.nutritionist.domain.model.PlanItemType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CoachPlanRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

class FakeCoachPlanRepository : CoachPlanRepository {
    val stored = MutableStateFlow<List<PlanAssignment>>(emptyList())
    var errorToReturn: Throwable? = null
    var refreshCount: Int = 0

    override fun observeClientAssignments(studentId: UserId): Flow<List<PlanAssignment>> =
        stored.map { list -> list.filter { it.studentId == studentId } }

    override suspend fun refresh(userId: UserId): Result<List<PlanAssignment>> {
        refreshCount++
        return errorToReturn?.let { Result.failure(it) } ?: Result.success(stored.value)
    }

    override suspend fun assign(
        linkId: CoachLinkId,
        planId: MealPlanTemplateId,
        note: String,
        suggestedStartDate: LocalDate?,
        dayOffsets: List<Int>,
        placeOnDate: Boolean,
    ): Result<PlanAssignment> {
        errorToReturn?.let { return Result.failure(it) }
        val created = planAssignment(
            id = "assignment-${stored.value.size + 1}",
            status = PlanAssignmentStatus.PROPOSED,
            startDate = suggestedStartDate,
        ).let { it.copy(linkId = linkId, note = note, plan = it.plan.copy(id = planId), dayOffsets = dayOffsets) }
        stored.value = stored.value + created
        return Result.success(created)
    }

    override suspend fun respond(
        assignmentId: PlanAssignmentId,
        accept: Boolean,
        startDate: LocalDate?,
    ): Result<PlanAssignment> = change(assignmentId) {
        it.copy(
            status = if (accept) PlanAssignmentStatus.ACCEPTED else PlanAssignmentStatus.DECLINED,
            startDate = if (accept) startDate else it.startDate,
        )
    }

    override suspend fun cancel(assignmentId: PlanAssignmentId): Result<PlanAssignment> =
        change(assignmentId) { it.copy(status = PlanAssignmentStatus.CANCELLED) }

    override suspend fun markDayApplied(assignmentId: PlanAssignmentId, dayNumber: Int) {
        change(assignmentId) { it.copy(appliedDays = it.appliedDays + dayNumber) }
    }

    private fun change(id: PlanAssignmentId, update: (PlanAssignment) -> PlanAssignment): Result<PlanAssignment> {
        errorToReturn?.let { return Result.failure(it) }
        val current = stored.value.firstOrNull { it.id == id }
            ?: return Result.failure(NoSuchElementException("Assignment ${id.raw} not found"))
        val updated = update(current)
        stored.value = stored.value.map { if (it.id == id) updated else it }
        return Result.success(updated)
    }
}

/** Назначение с двухдневным рационом: по одному блюду в день. */
fun planAssignment(
    id: String = "assignment-1",
    status: PlanAssignmentStatus = PlanAssignmentStatus.ACCEPTED,
    startDate: LocalDate? = LocalDate(2026, 12, 1),
    studentId: String = "student-1",
    durationDays: Int = 2,
): PlanAssignment {
    val planId = MealPlanTemplateId("plan-1")
    val days = (1..durationDays).map { day ->
        MealPlanDay(
            dayNumber = day,
            items = listOf(
                MealPlanItem(
                    id = MealPlanItemId("item-$day"),
                    planId = planId,
                    dayNumber = day,
                    mealSlot = MealType.BREAKFAST,
                    itemType = PlanItemType.PRODUCT,
                    itemId = "product-$day",
                    nameSnapshot = "Творог $day",
                    weightGrams = 150.0,
                    nutrition = NutritionFacts(calories = 180.0, proteins = 27.0, fats = 7.0, carbs = 5.0),
                ),
            ),
        )
    }
    return PlanAssignment(
        id = PlanAssignmentId(id),
        linkId = CoachLinkId("link-1"),
        coachId = UserId("coach-1"),
        studentId = UserId(studentId),
        status = status,
        plan = MealPlanTemplate(
            id = planId,
            authorId = UserId("coach-1"),
            title = "Сушка",
            durationDays = durationDays,
            days = days,
        ),
        startDate = startDate,
        hasAccess = true,
    )
}
