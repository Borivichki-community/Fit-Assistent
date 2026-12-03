package dev.andre.nutritionist.domain.notification

import dev.andre.nutritionist.domain.model.CoachingEventType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.usecase.NotificationFeed

/**
 * Решает, о чём сообщить системным уведомлением: о новых приглашениях, непрочитанных событиях тренера
 * и клиента и об ошибках отправки. Обычная очередь синхронизации не является поводом для уведомления.
 */
data class AnnouncementPlan(
    val toAnnounce: List<AppNotification>,
    /** Ключи уже показанных (или намеренно пропущенных) уведомлений, которые всё ещё актуальны. */
    val stillAnnounced: Set<String>,
) {
    companion object {
        /** [updates] равен null, если ленту событий получить не удалось. */
        fun of(
            feed: NotificationFeed,
            announced: Set<String>,
            userId: UserId? = null,
            updates: List<AppNotification.CoachingUpdate>? = emptyList(),
        ): AnnouncementPlan {
            val unread = updates.orEmpty().filter { it.entry.isUnread }
            val invitedLinks = unread
                .filter { it.entry.event.type == CoachingEventType.LINK_INVITED }
                .map { it.entry.event.linkId }
                .toSet()
            // О приглашении, о котором уже есть событие, второй раз не сообщаем.
            val (covered, own) = feed.items.partition { it is AppNotification.CoachInvite && it.linkId in invitedLinks }
            val alerting = own.filter { notification ->
                when (notification) {
                    is AppNotification.CoachInvite -> true
                    is AppNotification.SyncProblem -> notification.failedCount > 0
                    is AppNotification.CoachingUpdate -> false
                }
            }
            val shown = unread.take(MAX_UPDATES)
            // Накопившиеся старые события не должны сыпаться пачками при следующих проверках.
            val skipped = covered.map { it.key } + unread.drop(MAX_UPDATES).map { it.key }
            val keys = (alerting + shown).map { it.key }.toSet()
            // Без ответа сервера нельзя считать прежние уведомления исчезнувшими.
            val unknown = announced.filter { key ->
                (feed.invitesUnavailable && key.startsWith(INVITE_PREFIX)) ||
                    (
                        key.startsWith(EVENT_PREFIX) &&
                            (updates == null || userId == null || !key.startsWith("$EVENT_PREFIX${userId.raw}:"))
                        )
            }
            return AnnouncementPlan(
                toAnnounce = (alerting + shown).filter { it.key !in announced },
                stillAnnounced = announced.intersect(keys) + unknown + skipped,
            )
        }

        private const val INVITE_PREFIX = "invite:"
        private const val EVENT_PREFIX = "event:"
        private const val MAX_UPDATES = 5
    }
}
