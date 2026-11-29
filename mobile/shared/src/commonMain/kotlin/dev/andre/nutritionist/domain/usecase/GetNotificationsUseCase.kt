package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CoachLinkInitiator
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.notification.AppNotification
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

data class NotificationFeed(
    val items: List<AppNotification>,
    /** true, если приглашения не удалось запросить: лента неполная. */
    val invitesUnavailable: Boolean = false,
)

/**
 * Собирает ленту из приглашений тренера (сервер) и состояния отправки дневника (локальная база).
 * Отсутствие сети не скрывает локальные проблемы синхронизации.
 */
class GetNotificationsUseCase(
    private val coachingRepository: CoachingRepository,
    private val diaryRepository: DiaryRepository,
    private val socialRepository: SocialRepository,
    private val dispatchers: CoroutineDispatchers,
) {
    suspend operator fun invoke(userId: UserId): Result<NotificationFeed> = withContext(dispatchers.io) {
        runCatching {
            val links = coachingRepository.getCoachLinks(CoachLinkStatus.PENDING)
            links.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            // Свои заявки тренеру ответа не требуют: уведомляем только о приглашениях.
            val pendingForMe = links.getOrDefault(emptyList())
                .filter {
                    it.studentId == userId && it.status == CoachLinkStatus.PENDING &&
                        it.initiator == CoachLinkInitiator.COACH
                }
            val names = pendingForMe.map { it.coachId }.distinct()
                .takeIf { it.isNotEmpty() }
                ?.let { socialRepository.getPublicProfiles(it).getOrNull() }
                .orEmpty()
                .associate { it.userId to it.displayName }
            val invites = pendingForMe.map { link ->
                AppNotification.CoachInvite(
                    linkId = link.id,
                    coachId = link.coachId,
                    coachName = names[link.coachId]?.takeIf { it.isNotBlank() },
                    canViewDiary = link.canViewDiary,
                )
            }
            val failed = diaryRepository.getFailedRecords().size
            val pending = diaryRepository.getPendingRecords().size
            val sync = AppNotification.SyncProblem(failed, pending).takeIf { failed > 0 || pending > 0 }
            NotificationFeed(
                items = invites + listOfNotNull(sync),
                invitesUnavailable = links.isFailure,
            )
        }.onFailure { if (it is CancellationException) throw it }
    }
}
