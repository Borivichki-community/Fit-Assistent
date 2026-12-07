package com.budgetntr.proto.recipe.v1

import com.budgetntr.proto.profile.v1.TimestampProto

/*
 * Сообщения тренерских методов: заявки, назначения рационов и права доступа (proto/nutritionist/recipe/v1).
 */

data class RequestCoachRequest(
    val coachId: String = "",
    val canViewDiary: Boolean = false,
)

data class UpdateCoachLinkRequest(
    val linkId: String = "",
    val canViewDiary: Boolean = false,
)

data class UpdateCoachLinkProgressRequest(
    val linkId: String = "",
    val canViewProgress: Boolean = false,
)

/** Нормы, которые тренер назначает клиенту; [reset] возвращает автоматический расчёт. */
data class SetClientTargetsRequest(
    val clientId: String = "",
    val targetCalories: Int = 0,
    val targetProteinsGrams: Double = 0.0,
    val targetFatsGrams: Double = 0.0,
    val targetCarbsGrams: Double = 0.0,
    val reset: Boolean = false,
)

data class EndCoachLinkRequest(val linkId: String = "")

/** Ответ RequestCoach, UpdateCoachLink и EndCoachLink: в каждом связь лежит в первом поле. */
data class CoachLinkResponse(val link: CoachStudentLinkDtoProto = CoachStudentLinkDtoProto())

enum class PlanAssignmentStatusProto(val value: Int) {
    PLAN_ASSIGNMENT_STATUS_UNSPECIFIED(0),
    PLAN_ASSIGNMENT_STATUS_PROPOSED(1),
    PLAN_ASSIGNMENT_STATUS_ACCEPTED(2),
    PLAN_ASSIGNMENT_STATUS_DECLINED(3),
    PLAN_ASSIGNMENT_STATUS_CANCELLED(4),
    UNRECOGNIZED(-1),
    ;

    companion object {
        fun fromValue(value: Int): PlanAssignmentStatusProto = entries.firstOrNull { it.value == value } ?: UNRECOGNIZED
    }
}

data class PlanAssignmentDtoProto(
    val id: String = "",
    val linkId: String = "",
    val coachId: String = "",
    val studentId: String = "",
    val status: PlanAssignmentStatusProto = PlanAssignmentStatusProto.PLAN_ASSIGNMENT_STATUS_UNSPECIFIED,
    val startDate: String = "",
    val note: String = "",
    val createdAt: TimestampProto? = null,
    val mealPlan: MealPlanTemplateDtoProto = MealPlanTemplateDtoProto(),
    val hasAccess: Boolean = false,
    val accessExpiresAt: TimestampProto? = null,
    val dayOffsets: List<Int> = emptyList(),
)

data class AssignMealPlanRequest(
    val linkId: String = "",
    val planId: String = "",
    val note: String = "",
    val suggestedStartDate: String = "",
    val dayOffsets: List<Int> = emptyList(),
    val placeOnDate: Boolean = false,
)

data class RespondMealPlanAssignmentRequest(
    val assignmentId: String = "",
    val accept: Boolean = false,
    val startDate: String = "",
)

data class CancelMealPlanAssignmentRequest(val assignmentId: String = "")

/** Ответ Assign, Respond и Cancel: назначение в первом поле. */
data class PlanAssignmentResponse(val assignment: PlanAssignmentDtoProto = PlanAssignmentDtoProto())

data class ListMealPlanAssignmentsResponse(val assignments: List<PlanAssignmentDtoProto> = emptyList())

data class EntitlementDtoProto(
    val grant: AccessGrantDtoProto = AccessGrantDtoProto(),
    val title: String = "",
    val isActive: Boolean = false,
)

data class ListMyEntitlementsResponse(val entitlements: List<EntitlementDtoProto> = emptyList())

/** Нормы клиента из profile-service. */
data class ClientTargetsDtoProto(
    val clientId: String = "",
    val goalType: Int = 0,
    val targetCalories: Int = 0,
    val targetProteinsGrams: Double = 0.0,
    val targetFatsGrams: Double = 0.0,
    val targetCarbsGrams: Double = 0.0,
    val weeklyBudget: Double = 0.0,
)

data class CoachingEventDtoProto(
    val id: String = "",
    val type: Int = 0,
    val linkId: String = "",
    val coachId: String = "",
    val studentId: String = "",
    val actorId: String = "",
    val planTitle: String = "",
    val note: String = "",
    val createdAt: TimestampProto? = null,
)

data class ListCoachingEventsResponse(val events: List<CoachingEventDtoProto> = emptyList())
