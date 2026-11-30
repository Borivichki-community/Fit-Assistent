package dev.andre.nutritionist.data.mapper

import com.budgetntr.proto.recipe.v1.CoachingEventDtoProto
import dev.andre.nutritionist.domain.model.CoachingEvent
import dev.andre.nutritionist.domain.model.CoachingEventId
import dev.andre.nutritionist.domain.model.CoachingEventType
import com.budgetntr.proto.recipe.v1.ClientTargetsDtoProto
import com.budgetntr.proto.recipe.v1.EntitlementDtoProto
import com.budgetntr.proto.recipe.v1.PlanAssignmentDtoProto
import com.budgetntr.proto.recipe.v1.PlanAssignmentStatusProto
import dev.andre.nutritionist.data.mapper.RecipeCatalogDtoMapper.toDomain
import dev.andre.nutritionist.domain.model.ClientTargets
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.Entitlement
import dev.andre.nutritionist.domain.model.GoalType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.PlanAssignmentStatus
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

object CoachingDtoMapper {

    fun PlanAssignmentDtoProto.toDomain(): PlanAssignment = PlanAssignment(
        id = PlanAssignmentId(id),
        linkId = CoachLinkId(linkId),
        coachId = UserId(coachId),
        studentId = UserId(studentId),
        status = status.toDomain(),
        plan = mealPlan.toDomain(),
        startDate = startDate.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) },
        note = note,
        hasAccess = hasAccess,
        accessExpiresAt = accessExpiresAt?.let { Instant.fromEpochSeconds(it.seconds, it.nanos) },
        createdAt = createdAt?.let { Instant.fromEpochSeconds(it.seconds, it.nanos) },
        dayOffsets = dayOffsets,
    )

    /** Незнакомый статус показывается отозванным: по такому назначению нельзя совершить никаких действий. */
    fun PlanAssignmentStatusProto.toDomain(): PlanAssignmentStatus = when (this) {
        PlanAssignmentStatusProto.PLAN_ASSIGNMENT_STATUS_PROPOSED -> PlanAssignmentStatus.PROPOSED
        PlanAssignmentStatusProto.PLAN_ASSIGNMENT_STATUS_ACCEPTED -> PlanAssignmentStatus.ACCEPTED
        PlanAssignmentStatusProto.PLAN_ASSIGNMENT_STATUS_DECLINED -> PlanAssignmentStatus.DECLINED
        PlanAssignmentStatusProto.PLAN_ASSIGNMENT_STATUS_CANCELLED,
        PlanAssignmentStatusProto.PLAN_ASSIGNMENT_STATUS_UNSPECIFIED,
        PlanAssignmentStatusProto.UNRECOGNIZED,
        -> PlanAssignmentStatus.CANCELLED
    }

    fun EntitlementDtoProto.toDomain(): Entitlement =
        Entitlement(grant = grant.toDomain(), title = title, isActive = isActive)

    // Тип, добавленный на сервере позже, приходит как UNSPECIFIED и не показывается.
    fun CoachingEventDtoProto.toDomain(): CoachingEvent = CoachingEvent(
        id = CoachingEventId(id),
        type = CoachingEventType.entries.getOrNull(type) ?: CoachingEventType.UNSPECIFIED,
        linkId = CoachLinkId(linkId),
        coachId = UserId(coachId),
        studentId = UserId(studentId),
        actorId = UserId(actorId),
        planTitle = planTitle,
        note = note,
        createdAt = createdAt?.let { Instant.fromEpochSeconds(it.seconds, it.nanos) } ?: Instant.fromEpochSeconds(0),
    )

    fun ClientTargetsDtoProto.toDomain(): ClientTargets = ClientTargets(
        clientId = UserId(clientId),
        goalType = when (goalType) {
            GOAL_LOSE_WEIGHT -> GoalType.LOSE_WEIGHT
            GOAL_MAINTAIN -> GoalType.MAINTAIN
            GOAL_GAIN_WEIGHT -> GoalType.GAIN_WEIGHT
            else -> GoalType.UNKNOWN
        },
        calories = targetCalories,
        proteinsGrams = targetProteinsGrams,
        fatsGrams = targetFatsGrams,
        carbsGrams = targetCarbsGrams,
        weeklyBudget = Money.fromRubles(weeklyBudget),
    )

    private const val GOAL_LOSE_WEIGHT = 1
    private const val GOAL_MAINTAIN = 2
    private const val GOAL_GAIN_WEIGHT = 3
}
