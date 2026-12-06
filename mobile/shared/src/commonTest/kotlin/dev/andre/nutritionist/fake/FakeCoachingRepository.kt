package dev.andre.nutritionist.fake

import dev.andre.nutritionist.domain.model.CoachingEvent
import dev.andre.nutritionist.domain.model.AccessGrant
import dev.andre.nutritionist.domain.model.AccessGrantId
import dev.andre.nutritionist.domain.model.ClientTargets
import dev.andre.nutritionist.domain.model.CoachDayNote
import dev.andre.nutritionist.domain.model.CoachLinkInitiator
import dev.andre.nutritionist.domain.model.Entitlement
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.GrantSource
import dev.andre.nutritionist.domain.model.GrantTargetType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CoachingRepository
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

class FakeCoachingRepository : CoachingRepository {
    override suspend fun publishFeedback(linkId: CoachLinkId, feedback: String, key: IdempotencyKey): Result<String> =
        Result.success(feedback)
    val links = mutableListOf<CoachStudentLink>()
    val grants = mutableListOf<AccessGrant>()
    var errorToThrow: Throwable? = null
    var lastInvitedCoachId: UserId = UserId("coach-1")
    val dayNotes = mutableMapOf<CoachLinkId, List<CoachDayNote>>()

    override suspend fun getDayNotes(linkId: CoachLinkId, from: LocalDate, to: LocalDate): Result<List<CoachDayNote>> {
        errorToThrow?.let { return Result.failure(it) }
        return Result.success(dayNotes[linkId].orEmpty().filter { it.date in from..to })
    }

    override suspend fun getCoachLinks(statusFilter: CoachLinkStatus?): Result<List<CoachStudentLink>> {
        errorToThrow?.let { return Result.failure(it) }
        val filtered = if (statusFilter == null) links.toList() else links.filter { it.status == statusFilter }
        return Result.success(filtered)
    }

    override suspend fun inviteStudent(
        studentId: UserId,
        canViewDiary: Boolean,
    ): Result<CoachStudentLink> {
        errorToThrow?.let { return Result.failure(it) }
        val link = CoachStudentLink(
            id = CoachLinkId("link-${links.size + 1}"),
            coachId = lastInvitedCoachId,
            studentId = studentId,
            status = CoachLinkStatus.PENDING,
            canViewDiary = canViewDiary,
        )
        links.removeAll { it.id == link.id }
        links.add(link)
        return Result.success(link)
    }

    val entitlements = mutableListOf<Entitlement>()
    val targets = mutableMapOf<UserId, ClientTargets>()
    var lastRequestingStudentId: UserId = UserId("student-1")

    override suspend fun requestCoach(coachId: UserId, canViewDiary: Boolean): Result<CoachStudentLink> {
        errorToThrow?.let { return Result.failure(it) }
        val link = CoachStudentLink(
            id = CoachLinkId("link-${links.size + 1}"),
            coachId = coachId,
            studentId = lastRequestingStudentId,
            status = CoachLinkStatus.PENDING,
            canViewDiary = canViewDiary,
            initiator = CoachLinkInitiator.STUDENT,
        )
        links.add(link)
        return Result.success(link)
    }

    override suspend fun respondCoachInvite(
        linkId: CoachLinkId,
        accept: Boolean,
        canViewDiary: Boolean?,
    ): Result<CoachStudentLink> = change(linkId) {
        it.copy(
            status = if (accept) CoachLinkStatus.ACTIVE else CoachLinkStatus.REVOKED,
            canViewDiary = canViewDiary ?: it.canViewDiary,
        )
    }

    override suspend fun updateDiaryAccess(linkId: CoachLinkId, canViewDiary: Boolean): Result<CoachStudentLink> =
        change(linkId) { it.copy(canViewDiary = canViewDiary) }

    override suspend fun updateProgressAccess(linkId: CoachLinkId, canViewProgress: Boolean): Result<CoachStudentLink> =
        change(linkId) { it.copy(canViewProgress = canViewProgress) }

    /** Назначенные тренером нормы; null - действует расчёт. */
    var assignedTargets: ClientTargets? = null

    override suspend fun setClientTargets(
        clientId: UserId,
        calories: Int,
        proteinsGrams: Double,
        fatsGrams: Double,
        carbsGrams: Double,
    ): Result<ClientTargets> {
        errorToThrow?.let { return Result.failure(it) }
        val base = targets[clientId] ?: return Result.failure(IllegalStateException("no profile"))
        return Result.success(
            base.copy(calories = calories, proteinsGrams = proteinsGrams, fatsGrams = fatsGrams, carbsGrams = carbsGrams),
        ).also { assignedTargets = it.getOrNull() }
    }

    override suspend fun resetClientTargets(clientId: UserId): Result<ClientTargets> {
        assignedTargets = null
        return targets[clientId]?.let { Result.success(it) } ?: Result.failure(IllegalStateException("no profile"))
    }

    override suspend fun endLink(linkId: CoachLinkId): Result<CoachStudentLink> =
        change(linkId) { it.copy(status = CoachLinkStatus.REVOKED) }

    val events = mutableListOf<CoachingEvent>()

    override suspend fun getEvents(): Result<List<CoachingEvent>> =
        errorToThrow?.let { Result.failure(it) } ?: Result.success(events.toList())

    override suspend fun getEntitlements(): Result<List<Entitlement>> =
        errorToThrow?.let { Result.failure(it) } ?: Result.success(entitlements.toList())

    override suspend fun getClientTargets(clientId: UserId): Result<ClientTargets> {
        errorToThrow?.let { return Result.failure(it) }
        return targets[clientId]?.let { Result.success(it) }
            ?: Result.failure(NoSuchElementException("No targets for ${clientId.raw}"))
    }

    private fun change(
        linkId: CoachLinkId,
        update: (CoachStudentLink) -> CoachStudentLink,
    ): Result<CoachStudentLink> {
        errorToThrow?.let { return Result.failure(it) }
        val index = links.indexOfFirst { it.id == linkId }
        if (index < 0) return Result.failure(NoSuchElementException("Link $linkId not found"))
        val updated = update(links[index])
        links[index] = updated
        return Result.success(updated)
    }

    override suspend fun grantAccess(
        userId: UserId,
        targetType: GrantTargetType,
        targetId: String,
        grantSource: GrantSource,
        expiresAt: Instant?,
    ): Result<AccessGrant> {
        errorToThrow?.let { return Result.failure(it) }
        val grant = AccessGrant(
            id = AccessGrantId("grant-${grants.size + 1}"),
            userId = userId,
            targetType = targetType,
            targetId = targetId,
            grantSource = grantSource,
            grantedBy = lastInvitedCoachId,
        )
        grants.add(grant)
        return Result.success(grant)
    }

    override suspend fun revokeAccess(grantId: AccessGrantId): Result<Unit> {
        errorToThrow?.let { return Result.failure(it) }
        grants.removeAll { it.id == grantId }
        return Result.success(Unit)
    }
}
