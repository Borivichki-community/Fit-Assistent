package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.domain.model.CoachDayNote
import kotlinx.datetime.LocalDate
import dev.andre.nutritionist.domain.model.CoachingEvent
import dev.andre.nutritionist.data.remote.CoachingRemoteDataSource
import dev.andre.nutritionist.data.remote.RecipeRemoteDataSource
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.AccessGrant
import dev.andre.nutritionist.domain.model.AccessGrantId
import dev.andre.nutritionist.domain.model.ClientTargets
import dev.andre.nutritionist.domain.model.Entitlement
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.GrantSource
import dev.andre.nutritionist.domain.model.GrantTargetType
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.repository.CoachDayNoteCache
import dev.andre.nutritionist.domain.repository.CoachLinkCache
import dev.andre.nutritionist.domain.repository.CoachingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlin.time.Instant

class CoachingRepositoryImpl(
    private val remoteDataSource: RecipeRemoteDataSource,
    private val coaching: CoachingRemoteDataSource,
    private val dispatchers: CoroutineDispatchers,
    private val linkCache: CoachLinkCache? = null,
    private val userIdProvider: UserIdProvider? = null,
    private val dayNoteCache: CoachDayNoteCache? = null,
) : CoachingRepository {
    override suspend fun requestCoach(coachId: UserId, canViewDiary: Boolean): Result<CoachStudentLink> =
        coaching.requestCoach(coachId, canViewDiary)

    override suspend fun updateDiaryAccess(linkId: CoachLinkId, canViewDiary: Boolean): Result<CoachStudentLink> =
        coaching.updateDiaryAccess(linkId, canViewDiary)

    override suspend fun updateProgressAccess(linkId: CoachLinkId, canViewProgress: Boolean): Result<CoachStudentLink> =
        coaching.updateProgressAccess(linkId, canViewProgress)

    override suspend fun setClientTargets(
        clientId: UserId,
        calories: Int,
        proteinsGrams: Double,
        fatsGrams: Double,
        carbsGrams: Double,
    ): Result<ClientTargets> = coaching.setClientTargets(clientId, calories, proteinsGrams, fatsGrams, carbsGrams)

    override suspend fun resetClientTargets(clientId: UserId): Result<ClientTargets> =
        coaching.resetClientTargets(clientId)

    override suspend fun endLink(linkId: CoachLinkId): Result<CoachStudentLink> = coaching.endLink(linkId)

    override suspend fun getEntitlements(): Result<List<Entitlement>> = coaching.listEntitlements()

    override suspend fun getClientTargets(clientId: UserId): Result<ClientTargets> = coaching.getClientTargets(clientId)

    override suspend fun publishDayNote(
        linkId: CoachLinkId,
        day: LocalDate,
        text: String,
        approved: Boolean,
        key: IdempotencyKey,
    ): Result<String> =
        withContext(dispatchers.io) { remoteDataSource.publishDayNote(linkId, day, text, approved, key) }

    override suspend fun getDayNotes(
        linkId: CoachLinkId,
        from: LocalDate,
        to: LocalDate,
    ): Result<List<CoachDayNote>> = withContext(dispatchers.io) {
        remoteDataSource.getDayNotes(linkId, from, to)
            .onSuccess { dayNoteCache?.write(linkId, from, to, it) }
            .recoverCatching { error ->
                if (error is CancellationException) throw error
                if (error !is DomainError.NetworkUnavailable) throw error
                val saved = dayNoteCache?.read(linkId) ?: throw error
                saved.filter { it.date in from..to }
            }
    }

    override suspend fun publishFeedback(linkId: CoachLinkId, feedback: String, key: IdempotencyKey): Result<String> =
        withContext(dispatchers.io) { remoteDataSource.publishFeedback(linkId, feedback, key) }

    override suspend fun getCoachLinks(statusFilter: CoachLinkStatus?): Result<List<CoachStudentLink>> =
        withContext(dispatchers.io) {
            val user = userIdProvider?.getUserId()
            // Список, уже лежащий на устройстве, не ждёт молчащий сервер дольше пары секунд.
            val hasSaved = user != null && linkCache?.read(user) != null
            val remote = if (hasSaved) {
                sendWithoutWaiting { remoteDataSource.listCoachLinks(statusFilter) }
            } else {
                remoteDataSource.listCoachLinks(statusFilter)
            }
            remote
                .onSuccess { links ->
                    // Сохраняется только полный список: отобранный по статусу его не заменяет.
                    if (statusFilter == null && user != null) linkCache?.write(user, links)
                }
                .recoverCatching { error ->
                    if (error is CancellationException) throw error
                    if (error !is DomainError.NetworkUnavailable || user == null) throw error
                    val saved = linkCache?.read(user) ?: throw error
                    saved.filter { statusFilter == null || it.status == statusFilter }
                }
        }

    override suspend fun inviteStudent(
        studentId: UserId,
        canViewDiary: Boolean,
    ): Result<CoachStudentLink> =
        withContext(dispatchers.io) {
            remoteDataSource.inviteStudent(
                studentId = studentId,
                canViewDiary = canViewDiary,
                idempotencyKey = IdempotencyKey.generate().raw,
            ).onFailure { error ->
                if (error is CancellationException) throw error
            }
        }

    override suspend fun respondCoachInvite(
        linkId: CoachLinkId,
        accept: Boolean,
        canViewDiary: Boolean?,
    ): Result<CoachStudentLink> =
        withContext(dispatchers.io) {
            remoteDataSource.respondCoachInvite(
                linkId = linkId,
                accept = accept,
                idempotencyKey = IdempotencyKey.generate().raw,
                canViewDiary = canViewDiary,
            ).onFailure { error ->
                if (error is CancellationException) throw error
            }
        }

    override suspend fun grantAccess(
        userId: UserId,
        targetType: GrantTargetType,
        targetId: String,
        grantSource: GrantSource,
        expiresAt: Instant?,
    ): Result<AccessGrant> =
        withContext(dispatchers.io) {
            remoteDataSource.grantAccess(
                userId = userId,
                targetType = targetType,
                targetId = targetId,
                grantSource = grantSource,
                expiresAt = expiresAt,
                idempotencyKey = IdempotencyKey.generate().raw,
            ).onFailure { error ->
                if (error is CancellationException) throw error
            }
        }

    override suspend fun revokeAccess(grantId: AccessGrantId): Result<Unit> =
        withContext(dispatchers.io) {
            remoteDataSource.revokeAccess(
                grantId = grantId,
                idempotencyKey = IdempotencyKey.generate().raw,
            ).onFailure { error ->
                if (error is CancellationException) throw error
            }
        }

    override suspend fun getEvents(): Result<List<CoachingEvent>> = coaching.listCoachingEvents()
}
