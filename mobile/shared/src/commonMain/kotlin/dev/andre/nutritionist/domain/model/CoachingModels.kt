package dev.andre.nutritionist.domain.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/** Кто отправил приглашение или заявку: отвечает всегда другая сторона. */
enum class CoachLinkInitiator { COACH, STUDENT }

enum class CoachLinkStatus {
    UNSPECIFIED,
    PENDING,
    ACTIVE,
    REVOKED,
}

data class CoachStudentLink(
    val id: CoachLinkId,
    val coachId: UserId,
    val studentId: UserId,
    val status: CoachLinkStatus,
    val canViewDiary: Boolean = false,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
    val feedback: String? = null,
    val initiator: CoachLinkInitiator = CoachLinkInitiator.COACH,
    /** Замеры и фото прогресса открыты тренеру: отдельное разрешение клиента, не связанное с дневником. */
    val canViewProgress: Boolean = false,
)

enum class GrantSource {
    UNSPECIFIED,
    COACH_GRANT,
    PURCHASE,
    SUBSCRIPTION,
}

enum class GrantTargetType {
    RECIPE,
    MEAL_PLAN,
}

data class AccessGrant(
    val id: AccessGrantId,
    val userId: UserId,
    val targetType: GrantTargetType,
    val targetId: String,
    val grantSource: GrantSource,
    val grantedBy: UserId? = null,
    val expiresAt: Instant? = null,
    val createdAt: Instant? = null,
)

enum class PlanAssignmentStatus { PROPOSED, ACCEPTED, DECLINED, CANCELLED }

/** Рацион, предложенный тренером клиенту. Принятый хранится на устройстве вместе с блюдами. */
data class PlanAssignment(
    val id: PlanAssignmentId,
    val linkId: CoachLinkId,
    val coachId: UserId,
    val studentId: UserId,
    val status: PlanAssignmentStatus,
    val plan: MealPlanTemplate,
    /** Пожелание тренера, пока ответа нет; выбор клиента после принятия. */
    val startDate: LocalDate? = null,
    val note: String = "",
    val hasAccess: Boolean = false,
    /** null — доступ без срока. */
    val accessExpiresAt: Instant? = null,
    val createdAt: Instant? = null,
    /** Дни, уже перенесённые в дневник на этом устройстве. */
    val appliedDays: Set<Int> = emptySet(),
    /** Сколько дней от старта до каждого дня рациона, если тренер выбрал их в календаре; пусто — дни подряд. */
    val dayOffsets: List<Int> = emptyList(),
) {
    /** Блюда можно переносить в дневник: рацион принят и доступ ещё действует. */
    fun isUsable(now: Instant): Boolean {
        val expiresAt = accessExpiresAt
        return status == PlanAssignmentStatus.ACCEPTED && hasAccess && (expiresAt == null || expiresAt > now)
    }

    /** Дата дня рациона при старте [start]. */
    fun dateOfDay(
        start: LocalDate,
        dayNumber: Int,
    ): LocalDate = start.plus(offsetOf(dayNumber), DateTimeUnit.DAY)

    /** Номер дня рациона, приходящийся на дату, или null, если в этот день рациона нет. */
    fun dayNumberOn(date: LocalDate): Int? {
        val start = startDate ?: return null
        val offset = start.daysUntil(date)
        return (1..plan.durationDays).firstOrNull { offsetOf(it) == offset }
    }

    /** Дни, добавленные в план уже после назначения, идут подряд за последним выбранным. */
    private fun offsetOf(dayNumber: Int): Int =
        dayOffsets.getOrNull(dayNumber - 1) ?: ((dayOffsets.lastOrNull() ?: -1) + dayNumber - dayOffsets.size)
}

/** Доступ пользователя к закрытому или платному материалу. */
data class Entitlement(
    val grant: AccessGrant,
    val title: String,
    val isActive: Boolean,
)

/** Нормы клиента, с которыми тренер сравнивает факт из дневника. */
data class ClientTargets(
    val clientId: UserId,
    val goalType: GoalType,
    val calories: Int,
    val proteinsGrams: Double,
    val fatsGrams: Double,
    val carbsGrams: Double,
    val weeklyBudget: Money,
)

/** Шаг связи «тренер — клиент», о котором сообщает лента. */
enum class CoachingEventType {
    UNSPECIFIED,
    LINK_REQUESTED,
    LINK_INVITED,
    LINK_ACCEPTED,
    LINK_DECLINED,
    LINK_WITHDRAWN,
    LINK_ENDED,
    DIARY_ACCESS_GRANTED,
    DIARY_ACCESS_REVOKED,
    PLAN_PROPOSED,
    PLAN_ACCEPTED,
    PLAN_DECLINED,
    PLAN_CANCELLED,
    FEEDBACK_PUBLISHED,
    /** Тренер сам поставил план на дату, без согласия клиента. */
    PLAN_SCHEDULED,
}

data class CoachingEvent(
    val id: CoachingEventId,
    val type: CoachingEventType,
    val linkId: CoachLinkId,
    val coachId: UserId,
    val studentId: UserId,
    /** Участник, совершивший действие. */
    val actorId: UserId,
    val planTitle: String = "",
    val note: String = "",
    val createdAt: Instant,
)
