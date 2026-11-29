package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import dev.andre.nutritionist.recipe.persistence.entity.AssignmentStatus
import dev.andre.nutritionist.recipe.persistence.entity.CoachStudentLinkEntity
import dev.andre.nutritionist.recipe.persistence.repository.AccessGrantRepository
import dev.andre.nutritionist.recipe.persistence.repository.CoachStudentLinkRepository
import dev.andre.nutritionist.recipe.persistence.repository.MealPlanAssignmentRepository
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
                val isInitiator = caller == if (link.initiator == INITIATOR_STUDENT) link.studentId else link.coachId
                if (isInitiator && !auth.isAdmin) throw SecurityException("The other side answers this request")
                if (accept) {
                    link.status = ACTIVE
                    if (isStudent && canViewDiary != null) link.canViewDiary = canViewDiary
                    save(link)
                } else {
                    close(link)
                }
            }

            ACTIVE -> {
                if (accept) {
                    if (isStudent && canViewDiary != null) link.canViewDiary = canViewDiary
                    save(link)
                } else {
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
        link.canViewDiary = canViewDiary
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
        return if (link.status == REVOKED) link else close(link)
    }

    private fun open(
        coachId: String,
        studentId: String,
        initiator: String,
        canViewDiary: Boolean,
    ): CoachStudentLinkEntity {
        val existing =
            links.findByCoachIdAndStudentId(coachId, studentId)
                ?: return links.save(
                    CoachStudentLinkEntity(
                        coachId = coachId,
                        studentId = studentId,
                        status = PENDING,
                        canViewDiary = canViewDiary,
                        initiator = initiator,
                    ),
                )
        return when {
            existing.status == ACTIVE -> {
                existing
            }

            existing.status == PENDING && existing.initiator != initiator -> {
                // Встречная заявка — это согласие. Разрешение остаётся за клиентом.
                existing.status = ACTIVE
                if (initiator == INITIATOR_STUDENT) existing.canViewDiary = canViewDiary
                save(existing)
            }

            else -> {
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
