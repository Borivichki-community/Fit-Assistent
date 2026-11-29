package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CoachLinkInitiator
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.CoachingEvent
import dev.andre.nutritionist.domain.model.CoachingEventId
import dev.andre.nutritionist.domain.model.CoachingEventType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlin.time.Instant

data class InboxEntry(
    val event: CoachingEvent,
    val counterpartName: String?,
    val viewerIsCoach: Boolean,
    val isOwnAction: Boolean,
    val isUnread: Boolean,
    /** Связь ждёт ответа именно этого пользователя. */
    val awaitsAnswer: Boolean,
)

data class Inbox(val entries: List<InboxEntry>)

/**
 * Входящие тренера и клиента: лента событий, дополненная заявками, на которые ещё нужно ответить,
 * с именами собеседников и отметками о непрочитанном.
 */
class GetInboxUseCase(
    private val coachingRepository: CoachingRepository,
    private val socialRepository: SocialRepository,
    private val settingsRepository: AppSettingsRepository,
    private val dispatchers: CoroutineDispatchers,
) {
    suspend operator fun invoke(userId: UserId): Result<Inbox> = withContext(dispatchers.io) {
        runCatching {
            val events = coachingRepository.getEvents().getOrThrow()
                .filter { it.type != CoachingEventType.UNSPECIFIED }
            val pending = coachingRepository.getCoachLinks(CoachLinkStatus.PENDING).getOrThrow()
                .filter { it.status == CoachLinkStatus.PENDING && it.awaits(userId) }
            // Заявки, поданные до появления ленты, событий не имеют: показываем их по самой связи.
            val withoutEvent = pending
                .filter { link -> events.none { it.linkId == link.id && it.isOpening() } }
                .map { it.asEvent() }
            val all = (events + withoutEvent).sortedByDescending { it.createdAt }
            val others = all.map { if (it.coachId == userId) it.studentId else it.coachId }.distinct()
            val names = others.takeIf { it.isNotEmpty() }
                ?.let { ids -> socialRepository.getPublicProfiles(ids) }
                ?.also { result -> result.exceptionOrNull()?.let { if (it is CancellationException) throw it } }
                ?.getOrNull()
                .orEmpty()
                .associate { it.userId to it.displayName }
            val seenAt = settingsRepository.settings.value.inboxSeenAt[userId.raw] ?: 0L
            val pendingIds = pending.map { it.id }.toSet()
            val answerable = mutableSetOf<String>()
            Inbox(
                all.map { event ->
                    val isCoach = event.coachId == userId
                    val isOwn = event.actorId == userId
                    val other = if (isCoach) event.studentId else event.coachId
                    InboxEntry(
                        event = event,
                        counterpartName = names[other]?.takeIf { it.isNotBlank() },
                        viewerIsCoach = isCoach,
                        isOwnAction = isOwn,
                        isUnread = !isOwn && event.createdAt.toEpochMilliseconds() > seenAt,
                        // Кнопки ответа нужны только у самого свежего события открытой заявки.
                        awaitsAnswer = event.isOpening() && !isOwn && event.linkId in pendingIds &&
                            answerable.add(event.linkId.raw),
                    )
                },
            )
        }.onFailure { if (it is CancellationException) throw it }
    }

    private fun CoachStudentLink.awaits(userId: UserId): Boolean =
        (studentId == userId && initiator == CoachLinkInitiator.COACH) ||
            (coachId == userId && initiator == CoachLinkInitiator.STUDENT)

    private fun CoachingEvent.isOpening(): Boolean =
        type == CoachingEventType.LINK_REQUESTED || type == CoachingEventType.LINK_INVITED

    private fun CoachStudentLink.asEvent(): CoachingEvent {
        val byStudent = initiator == CoachLinkInitiator.STUDENT
        return CoachingEvent(
            id = CoachingEventId("link:${id.raw}"),
            type = if (byStudent) CoachingEventType.LINK_REQUESTED else CoachingEventType.LINK_INVITED,
            linkId = id,
            coachId = coachId,
            studentId = studentId,
            actorId = if (byStudent) studentId else coachId,
            createdAt = updatedAt ?: createdAt ?: Instant.fromEpochSeconds(0),
        )
    }
}
