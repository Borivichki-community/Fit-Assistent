package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import dev.andre.nutritionist.recipe.persistence.entity.CoachStudentLinkEntity
import dev.andre.nutritionist.recipe.persistence.repository.AccessGrantRepository
import dev.andre.nutritionist.recipe.persistence.repository.CoachStudentLinkRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
class CoachingAccessService(
    private val linkRepository: CoachStudentLinkRepository,
    private val grantRepository: AccessGrantRepository,
) {
    @Transactional(readOnly = true)
    fun listCoachLinks(
        statusFilter: String?,
        authContext: AuthContext,
    ): List<CoachStudentLinkEntity> {
        val currentUserId = checkNotNull(authContext.userId) { "Authentication required to list links" }

        // Find links where caller is coach or student
        val asCoach = linkRepository.findByCoachId(currentUserId)
        val asStudent = linkRepository.findByStudentId(currentUserId)
        val combined = (asCoach + asStudent).distinctBy { it.id }

        val normalizedFilter =
            statusFilter
                ?.trim()
                ?.uppercase()
                ?.removePrefix("COACH_LINK_STATUS_")
                ?.takeIf { it.isNotEmpty() && it != "UNSPECIFIED" && it != "UNRECOGNIZED" }

        return if (normalizedFilter != null) {
            combined.filter { it.status.uppercase() == normalizedFilter }
        } else {
            combined
        }
    }

    @Transactional(readOnly = true)
    fun checkCoachAccess(
        coachId: String,
        studentId: String,
        authContext: AuthContext,
    ): Pair<Boolean, Boolean> {
        val caller = authContext.userId
        if (caller != coachId && caller != studentId && !authContext.isAdmin) {
            throw SecurityException("Only participants can check coaching access")
        }
        val link = linkRepository.findByCoachIdAndStudentId(coachId, studentId)
        val isActive = link != null && link.status.equals("ACTIVE", ignoreCase = true)
        val canView = isActive && link.canViewDiary
        return Pair(isActive, canView)
    }

    @Transactional(readOnly = true)
    fun hasActiveAccessGrant(
        userId: String,
        targetType: String,
        targetId: UUID,
    ): Boolean {
        val grant =
            grantRepository.findByUserIdAndTargetTypeAndTargetId(userId, targetType.uppercase(), targetId)
                ?: return false
        val exp = grant.expiresAt
        return exp == null || exp.isAfter(Instant.now())
    }

    @Transactional(readOnly = true)
    fun getAllowedTargetIds(
        userId: String,
        targetType: String,
    ): Set<UUID> {
        val now = Instant.now()
        return grantRepository
            .findByUserId(userId)
            .filter { it.targetType.equals(targetType, ignoreCase = true) }
            .filter { it.expiresAt == null || it.expiresAt?.isAfter(now) == true }
            .map { it.targetId }
            .toSet()
    }
}
