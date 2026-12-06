package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import dev.andre.nutritionist.recipe.persistence.entity.AssignmentStatus
import dev.andre.nutritionist.recipe.persistence.entity.CoachStudentLinkEntity
import dev.andre.nutritionist.recipe.persistence.entity.CoachingEventType
import dev.andre.nutritionist.recipe.persistence.entity.UserBlockKey
import dev.andre.nutritionist.recipe.persistence.repository.AccessGrantRepository
import dev.andre.nutritionist.recipe.persistence.repository.CoachStudentLinkRepository
import dev.andre.nutritionist.recipe.persistence.repository.MealPlanAssignmentRepository
import dev.andre.nutritionist.recipe.persistence.repository.UserBlockRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/**
 * Жизненный цикл связи «тренер — клиент».
 *
 * Заявку отправляет любая сторона, отвечает на неё другая. Разрешением на просмотр дневника распоряжается только клиент.
 */
@Service
class CoachLinkService(
    private val links: CoachStudentLinkRepository,
    private val grants: AccessGrantRepository,
    private val assignments: MealPlanAssignmentRepository,
    private val events: CoachingEventService,
    private val blocks: UserBlockRepository,
) {
    @Transactional
    fun invite(
        studentId: String,
        canViewDiary: Boolean,
        auth: AuthContext,
    ): CoachStudentLinkEntity {
        val coachId = auth.requireUserId()
        require(studentId.isNotBlank() && studentId.length <= MAX_USER_ID_LENGTH) { "studentId must identify a user" }
        require(coachId != studentId) { "Cannot invite yourself" }
        return open(coachId, studentId, INITIATOR_COACH, canViewDiary)
    }

    @Transactional
    fun request(
        coachId: String,
        canViewDiary: Boolean,
        auth: AuthContext,
    ): CoachStudentLinkEntity {
        val studentId = auth.requireUserId()
        require(coachId.isNotBlank() && coachId.length <= MAX_USER_ID_LENGTH) { "coachId must identify a user" }
        require(coachId != studentId) { "Cannot apply to yourself" }
        return open(coachId, studentId, INITIATOR_STUDENT, canViewDiary)
    }

    @Transactional
    fun respond(
        linkId: UUID,
        accept: Boolean,
        canViewDiary: Boolean?,
        auth: AuthContext,
    ): CoachStudentLinkEntity {
        val caller = auth.requireUserId()
        val link = find(linkId)
        requireParticipant(link, caller, auth)
        val isStudent = link.studentId == caller
        return when (link.status) {
            PENDING -> {
                val isInitiator = caller == initiatorId(link)
                if (isInitiator && !auth.isAdmin) throw SecurityException("The other side answers this request")
                if (accept) {
                    link.status = ACTIVE
                    if (isStudent && canViewDiary != null) link.canViewDiary = canViewDiary
                    record(CoachingEventType.LINK_ACCEPTED, link, caller)
                    save(link)
                } else {
                    record(CoachingEventType.LINK_DECLINED, link, caller)
                    close(link)
                }
            }

            ACTIVE -> {
                if (accept) {
                    if (isStudent && canViewDiary != null) changeDiaryAccess(link, canViewDiary, caller)
                    save(link)
                } else {
                    record(CoachingEventType.LINK_ENDED, link, caller)
                    close(link)
                }
            }

            else -> {
                if (accept) throw CoachingStateException("The relationship has ended; send a new request")
                link
            }
        }
    }

    @Transactional
    fun updateDiaryPermission(
        linkId: UUID,
        canViewDiary: Boolean,
        auth: AuthContext,
    ): CoachStudentLinkEntity {
        val caller = auth.requireUserId()
        val link = find(linkId)
        if (link.studentId != caller && !auth.isAdmin) throw SecurityException("Only the client manages diary access")
        if (link.status == REVOKED) throw CoachingStateException("The relationship has ended")
        if (link.status == ACTIVE) changeDiaryAccess(link, canViewDiary, caller) else link.canViewDiary = canViewDiary
        return save(link)
    }

    /** Замеры и фото прогресса открывает или закрывает только клиент; в журнал событий это не пишется. */
    @Transactional
    fun updateProgressPermission(
        linkId: UUID,
        canViewProgress: Boolean,
        auth: AuthContext,
    ): CoachStudentLinkEntity {
        val caller = auth.requireUserId()
        val link = find(linkId)
        if (link.studentId != caller && !auth.isAdmin) throw SecurityException("Only the client manages progress access")
        if (link.status == REVOKED) throw CoachingStateException("The relationship has ended")
        link.canViewProgress = canViewProgress
        return save(link)
    }

    @Transactional
    fun end(
        linkId: UUID,
        auth: AuthContext,
    ): CoachStudentLinkEntity {
        val caller = auth.requireUserId()
        val link = find(linkId)
        requireParticipant(link, caller, auth)
        if (link.status == REVOKED) return link
        val type =
            when {
                link.status == ACTIVE -> CoachingEventType.LINK_ENDED
                caller == initiatorId(link) -> CoachingEventType.LINK_WITHDRAWN
                else -> CoachingEventType.LINK_DECLINED
            }
        record(type, link, caller)
        return close(link)
    }

    private fun open(
        coachId: String,
        studentId: String,
        initiator: String,
        canViewDiary: Boolean,
    ): CoachStudentLinkEntity {
        if (blocks.existsById(UserBlockKey(coachId, studentId)) || blocks.existsById(UserBlockKey(studentId, coachId))) {
            throw CoachingStateException("Этот пользователь недоступен для связи")
        }
        val caller = if (initiator == INITIATOR_STUDENT) studentId else coachId
        val opened =
            if (initiator == INITIATOR_STUDENT) CoachingEventType.LINK_REQUESTED else CoachingEventType.LINK_INVITED
        val existing =
            links.findByCoachIdAndStudentId(coachId, studentId)
                ?: return links
                    .save(
                        CoachStudentLinkEntity(
                            coachId = coachId,
                            studentId = studentId,
                            status = PENDING,
                            canViewDiary = canViewDiary,
                            initiator = initiator,
                        ),
                    ).also { record(opened, it, caller) }
        return when {
            existing.status == ACTIVE -> {
                existing
            }

            existing.status == PENDING && existing.initiator != initiator -> {
                // Встречная заявка — это согласие. Разрешение остаётся за клиентом.
                existing.status = ACTIVE
                if (initiator == INITIATOR_STUDENT) existing.canViewDiary = canViewDiary
                record(CoachingEventType.LINK_ACCEPTED, existing, caller)
                save(existing)
            }

            else -> {
                // Повтор неотвеченной заявки не создаёт второго уведомления.
                if (existing.status != PENDING) record(opened, existing, caller)
                existing.status = PENDING
                existing.initiator = initiator
                existing.canViewDiary = canViewDiary
                save(existing)
            }
        }
    }

    /** Прекращает связь: выданный тренером доступ закрывается, неотвеченные предложения отзываются. */
    private fun close(link: CoachStudentLinkEntity): CoachStudentLinkEntity {
        link.status = REVOKED
        grants.deleteAll(
            grants.findByUserId(link.studentId).filter {
                it.grantSource == EntitlementService.COACH_GRANT && it.grantedBy == link.coachId
            },
        )
        val now = Instant.now()
        assignments.findByLinkIdAndStatus(link.id, AssignmentStatus.PROPOSED).forEach {
            it.status = AssignmentStatus.CANCELLED
            it.updatedAt = now
        }
        return save(link)
    }

    private fun changeDiaryAccess(
        link: CoachStudentLinkEntity,
        canViewDiary: Boolean,
        caller: String,
    ) {
        if (link.canViewDiary == canViewDiary) return
        link.canViewDiary = canViewDiary
        val type =
            if (canViewDiary) CoachingEventType.DIARY_ACCESS_GRANTED else CoachingEventType.DIARY_ACCESS_REVOKED
        record(type, link, caller)
    }

    private fun initiatorId(link: CoachStudentLinkEntity): String =
        if (link.initiator == INITIATOR_STUDENT) link.studentId else link.coachId

    private fun record(
        type: CoachingEventType,
        link: CoachStudentLinkEntity,
        actorId: String,
    ) = events.record(type, CoachingParties(link.id, link.coachId, link.studentId), actorId)

    private fun find(linkId: UUID): CoachStudentLinkEntity =
        links.findById(linkId).orElseThrow { NoSuchElementException("Coach link with id $linkId not found") }

    private fun save(link: CoachStudentLinkEntity): CoachStudentLinkEntity {
        link.updatedAt = Instant.now()
        return links.save(link)
    }

    private fun requireParticipant(
        link: CoachStudentLinkEntity,
        caller: String,
        auth: AuthContext,
    ) {
        if (link.coachId != caller && link.studentId != caller && !auth.isAdmin) {
            throw SecurityException("Only participants can change this relationship")
        }
    }

    companion object {
        const val PENDING = "PENDING"
        const val ACTIVE = "ACTIVE"
        const val REVOKED = "REVOKED"
        const val INITIATOR_COACH = "COACH"
        const val INITIATOR_STUDENT = "STUDENT"
        private const val MAX_USER_ID_LENGTH = 64
    }
}

internal fun AuthContext.requireUserId(): String = checkNotNull(userId) { "Authentication required" }
