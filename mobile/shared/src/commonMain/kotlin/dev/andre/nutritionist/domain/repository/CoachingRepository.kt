package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.CoachDayNote
import kotlinx.datetime.LocalDate
import dev.andre.nutritionist.domain.model.CoachingEvent
import dev.andre.nutritionist.domain.model.AccessGrant
import dev.andre.nutritionist.domain.model.AccessGrantId
import dev.andre.nutritionist.domain.model.ClientTargets
import dev.andre.nutritionist.domain.model.Entitlement
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.GrantSource
import dev.andre.nutritionist.domain.model.GrantTargetType
import dev.andre.nutritionist.domain.model.UserId
import kotlin.time.Instant

interface CoachingRepository {
    suspend fun publishFeedback(linkId: CoachLinkId, feedback: String, key: IdempotencyKey): Result<String>

    /** Замечание или одобрение, относящееся к дню клиента. */
    suspend fun publishDayNote(
        linkId: CoachLinkId,
        day: LocalDate,
        text: String,
        approved: Boolean,
        key: IdempotencyKey,
    ): Result<String> = publishFeedback(linkId, text, key)

    suspend fun getDayNotes(linkId: CoachLinkId, from: LocalDate, to: LocalDate): Result<List<CoachDayNote>> =
        Result.success(emptyList())
    suspend fun getCoachLinks(
        statusFilter: CoachLinkStatus? = null,
    ): Result<List<CoachStudentLink>>

    suspend fun inviteStudent(
        studentId: UserId,
        canViewDiary: Boolean = false,
    ): Result<CoachStudentLink>

    /** Заявка клиента тренеру. */
    suspend fun requestCoach(
        coachId: UserId,
        canViewDiary: Boolean,
    ): Result<CoachStudentLink>

    /** Ответ на приглашение или заявку. [canViewDiary] учитывается только в ответе клиента. */
    suspend fun respondCoachInvite(
        linkId: CoachLinkId,
        accept: Boolean,
        canViewDiary: Boolean? = null,
    ): Result<CoachStudentLink>

    suspend fun updateDiaryAccess(
        linkId: CoachLinkId,
        canViewDiary: Boolean,
    ): Result<CoachStudentLink>

    /** Клиент открывает или закрывает тренеру замеры и фото прогресса. */
    suspend fun updateProgressAccess(
        linkId: CoachLinkId,
        canViewProgress: Boolean,
    ): Result<CoachStudentLink> = Result.failure(UnsupportedOperationException())

    /** Тренер назначает клиенту калории и БЖУ; клиент видит их в своём профиле. */
    suspend fun setClientTargets(
        clientId: UserId,
        calories: Int,
        proteinsGrams: Double,
        fatsGrams: Double,
        carbsGrams: Double,
    ): Result<ClientTargets> = Result.failure(UnsupportedOperationException())

    /** Возвращает клиенту автоматический расчёт норм. */
    suspend fun resetClientTargets(clientId: UserId): Result<ClientTargets> =
        Result.failure(UnsupportedOperationException())

    /** Прекращает связь или отзывает заявку. */
    suspend fun endLink(linkId: CoachLinkId): Result<CoachStudentLink>

    suspend fun getEntitlements(): Result<List<Entitlement>>

    suspend fun getClientTargets(clientId: UserId): Result<ClientTargets>

    suspend fun grantAccess(
        userId: UserId,
        targetType: GrantTargetType,
        targetId: String,
        grantSource: GrantSource = GrantSource.COACH_GRANT,
        expiresAt: Instant? = null,
    ): Result<AccessGrant>

    suspend fun revokeAccess(grantId: AccessGrantId): Result<Unit>

    /** Лента событий вошедшего пользователя, новые сверху. */
    suspend fun getEvents(): Result<List<CoachingEvent>>
}
