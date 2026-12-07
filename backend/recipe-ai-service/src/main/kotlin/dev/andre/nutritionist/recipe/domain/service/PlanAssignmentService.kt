package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import dev.andre.nutritionist.recipe.persistence.entity.AccessGrantEntity
import dev.andre.nutritionist.recipe.persistence.entity.AssignmentStatus
import dev.andre.nutritionist.recipe.persistence.entity.CoachingEventType
import dev.andre.nutritionist.recipe.persistence.entity.MealPlanAssignmentEntity
import dev.andre.nutritionist.recipe.persistence.entity.MealPlanEntity
import dev.andre.nutritionist.recipe.persistence.repository.AccessGrantRepository
import dev.andre.nutritionist.recipe.persistence.repository.CoachStudentLinkRepository
import dev.andre.nutritionist.recipe.persistence.repository.MealPlanAssignmentRepository
import dev.andre.nutritionist.recipe.persistence.repository.MealPlanRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.UUID

/** Назначение вместе с рационом и тем, может ли клиент сейчас открыть его блюда. */
data class AssignmentView(
    val assignment: MealPlanAssignmentEntity,
    val plan: MealPlanEntity,
    val hasAccess: Boolean,
    val accessExpiresAt: Instant?,
    /** Блюда показываются автору всегда, клиенту — пока действует доступ. */
    val showItems: Boolean,
)

/** Предложения рационов тренера клиенту: назначение, ответ клиента и отзыв. */
@Service
class PlanAssignmentService(
    private val assignments: MealPlanAssignmentRepository,
    private val links: CoachStudentLinkRepository,
    private val mealPlans: MealPlanRepository,
    private val grants: AccessGrantRepository,
    private val events: CoachingEventService,
) {
    @Transactional
    fun assign(
        linkId: UUID,
        planId: UUID,
        note: String,
        suggestedStartDate: String,
        auth: AuthContext,
        dayOffsets: List<Int> = emptyList(),
        placeOnDate: Boolean = false,
    ): AssignmentView {
        val coachId = auth.requireUserId()
        val link = links.findById(linkId).orElseThrow { NoSuchElementException("Coach link with id $linkId not found") }
        if (link.coachId != coachId) throw SecurityException("Only the coach of this relationship can assign plans")
        if (link.status != CoachLinkService.ACTIVE) throw CoachingStateException("The relationship is not active")
        val plan = planWithItems(planId)
        if (plan.authorId != coachId) throw SecurityException("Only your own plan can be assigned")
        require(plan.clientId == null || plan.clientId == link.studentId) { "The plan was made for another client" }
        require(plan.durationDays in MealPlanService.DURATION_DAYS) { "An assigned plan lasts 1 to 30 days" }
        require(plan.items.isNotEmpty()) { "An empty plan cannot be assigned" }
        require(note.length <= MAX_NOTE_LENGTH) { "note is longer than $MAX_NOTE_LENGTH characters" }
        val startDate = suggestedStartDate.takeIf { it.isNotBlank() }?.let(::parseDate)
        requireValidDays(dayOffsets, plan.durationDays, startDate)
        require(!placeOnDate || startDate != null) { "A plan placed on a date needs the start date" }

        val open =
            assignments
                .findByLinkIdAndStatus(linkId, AssignmentStatus.PROPOSED)
                .firstOrNull { it.planId == planId }
        val assignment =
            open ?: MealPlanAssignmentEntity(
                linkId = linkId,
                coachId = coachId,
                studentId = link.studentId,
                planId = planId,
            )
        assignment.note = note.trim().ifBlank { null }
        assignment.startDate = startDate
        assignment.dayOffsets = dayOffsets.takeIf { it.isNotEmpty() }?.joinToString(",")
        assignment.updatedAt = Instant.now()
        if (grants.findByUserIdAndTargetTypeAndTargetId(link.studentId, EntitlementService.MEAL_PLAN, planId) == null) {
            grants.save(
                AccessGrantEntity(
                    userId = link.studentId,
                    targetType = EntitlementService.MEAL_PLAN,
                    targetId = planId,
                    grantSource = EntitlementService.COACH_GRANT,
                    grantedBy = coachId,
                ),
            )
            assignment.createdGrant = true
        }
        if (placeOnDate) {
            // Тренер ставит план сам: клиенту не нужно соглашаться, план действует с выбранной даты.
            assignment.status = AssignmentStatus.ACCEPTED
            record(CoachingEventType.PLAN_SCHEDULED, assignment, plan.title, coachId)
        } else if (open == null) {
            // Повторная отправка того же предложения меняет только пожелания: нового уведомления нет.
            record(CoachingEventType.PLAN_PROPOSED, assignment, plan.title, coachId)
        }
        return view(assignments.save(assignment), plan, coachId)
    }

    @Transactional
    fun respond(
        assignmentId: UUID,
        accept: Boolean,
        startDate: String,
        auth: AuthContext,
    ): AssignmentView {
        val caller = auth.requireUserId()
        val assignment = find(assignmentId)
        if (assignment.studentId != caller && !auth.isAdmin) throw SecurityException("Only the client answers a proposal")
        val chosen = if (accept) parseDate(startDate) else null
        when (assignment.status) {
            AssignmentStatus.PROPOSED -> {
                requireActiveLink(assignment)
                if (accept) {
                    assignment.status = AssignmentStatus.ACCEPTED
                    assignment.startDate = chosen
                } else {
                    assignment.status = AssignmentStatus.DECLINED
                    closeUnusedGrant(assignment)
                }
                val type = if (accept) CoachingEventType.PLAN_ACCEPTED else CoachingEventType.PLAN_DECLINED
                record(type, assignment, planWithItems(assignment.planId).title, caller)
            }

            // Принятый рацион можно перенести на другую дату.
            AssignmentStatus.ACCEPTED -> {
                if (!accept) throw CoachingStateException("The plan has already been accepted")
                requireActiveLink(assignment)
                assignment.startDate = chosen
            }

            AssignmentStatus.DECLINED -> {
                if (accept) throw CoachingStateException("The plan has been declined")
            }

            AssignmentStatus.CANCELLED -> {
                throw CoachingStateException("The proposal has been withdrawn")
            }
        }
        assignment.updatedAt = Instant.now()
        return view(assignments.save(assignment), planWithItems(assignment.planId), caller)
    }

    @Transactional
    fun cancel(
        assignmentId: UUID,
        auth: AuthContext,
    ): AssignmentView {
        val caller = auth.requireUserId()
        val assignment = find(assignmentId)
        if (assignment.coachId != caller && !auth.isAdmin) throw SecurityException("Only the coach withdraws a proposal")
        when (assignment.status) {
            AssignmentStatus.PROPOSED -> {
                assignment.status = AssignmentStatus.CANCELLED
                assignment.updatedAt = Instant.now()
                closeUnusedGrant(assignment)
                record(CoachingEventType.PLAN_CANCELLED, assignment, planWithItems(assignment.planId).title, caller)
            }

            AssignmentStatus.CANCELLED -> {
                Unit
            }

            AssignmentStatus.ACCEPTED,
            AssignmentStatus.DECLINED,
            -> {
                throw CoachingStateException("The client has already answered")
            }
        }
        return view(assignments.save(assignment), planWithItems(assignment.planId), caller)
    }

    @Transactional(readOnly = true)
    fun list(
        status: AssignmentStatus?,
        auth: AuthContext,
    ): List<AssignmentView> {
        val caller = auth.requireUserId()
        val found =
            assignments
                .findByCoachIdOrStudentIdOrderByCreatedAtDesc(caller, caller)
                .filter { status == null || it.status == status }
        val plans = mealPlans.findWithItemsByIdIn(found.map { it.planId }.distinct()).associateBy { it.id }
        return found.mapNotNull { assignment -> plans[assignment.planId]?.let { view(assignment, it, caller) } }
    }

    private fun view(
        assignment: MealPlanAssignmentEntity,
        plan: MealPlanEntity,
        caller: String,
    ): AssignmentView {
        val grant =
            grants.findByUserIdAndTargetTypeAndTargetId(assignment.studentId, EntitlementService.MEAL_PLAN, plan.id)
        val isFree = plan.visibility.equals("PUBLIC", ignoreCase = true) && plan.accessMode.equals("FREE", ignoreCase = true)
        val hasAccess = isFree || grant?.isActive() == true
        return AssignmentView(
            assignment = assignment,
            plan = plan,
            hasAccess = hasAccess,
            accessExpiresAt = grant?.expiresAt,
            showItems = hasAccess || plan.authorId == caller,
        )
    }

    /** Закрывает доступ, открытый ради этого предложения, если рацион не держит другое назначение. */
    private fun closeUnusedGrant(assignment: MealPlanAssignmentEntity) {
        if (!assignment.createdGrant) return
        val others =
            assignments
                .findByStudentIdAndPlanId(assignment.studentId, assignment.planId)
                .filter { it.id != assignment.id }
        val heir =
            others.firstOrNull { it.status == AssignmentStatus.ACCEPTED || it.status == AssignmentStatus.PROPOSED }
        if (heir != null) {
            heir.createdGrant = true
            return
        }
        grants
            .findByUserIdAndTargetTypeAndTargetId(assignment.studentId, EntitlementService.MEAL_PLAN, assignment.planId)
            ?.takeIf { it.grantSource == EntitlementService.COACH_GRANT && it.grantedBy == assignment.coachId }
            ?.let(grants::delete)
    }

    private fun record(
        type: CoachingEventType,
        assignment: MealPlanAssignmentEntity,
        planTitle: String,
        actorId: String,
    ) = events.record(
        type = type,
        parties = CoachingParties(assignment.linkId, assignment.coachId, assignment.studentId),
        actorId = actorId,
        planTitle = planTitle,
    )

    private fun requireActiveLink(assignment: MealPlanAssignmentEntity) {
        val link = links.findById(assignment.linkId).orElse(null)
        if (link?.status != CoachLinkService.ACTIVE) throw CoachingStateException("The relationship is not active")
    }

    private fun find(assignmentId: UUID): MealPlanAssignmentEntity =
        assignments.findById(assignmentId).orElseThrow { NoSuchElementException("Assignment $assignmentId not found") }

    private fun planWithItems(planId: UUID): MealPlanEntity =
        mealPlans.findWithItemsById(planId) ?: throw NoSuchElementException("Meal plan with id $planId not found")

    /** Выбранные тренером дни: по одному на день рациона, от даты старта и по возрастанию. */
    private fun requireValidDays(
        offsets: List<Int>,
        durationDays: Int,
        startDate: LocalDate?,
    ) {
        if (offsets.isEmpty()) return
        require(startDate != null) { "Chosen days need a start date" }
        require(offsets.size == durationDays) { "One date is expected for every day of the plan" }
        require(offsets.first() == 0 && offsets.zipWithNext().all { (earlier, later) -> earlier < later }) {
            "Days must begin on the start date and increase"
        }
        require(offsets.last() <= MAX_DAY_OFFSET) { "Days must fit into one year" }
    }

    private fun parseDate(value: String): LocalDate =
        try {
            LocalDate.parse(value)
        } catch (invalid: DateTimeParseException) {
            throw IllegalArgumentException("start_date must be an ISO date", invalid)
        }

    private companion object {
        const val MAX_NOTE_LENGTH = 500
        const val MAX_DAY_OFFSET = 365
    }
}
