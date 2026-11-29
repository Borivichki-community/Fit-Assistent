package dev.andre.nutritionist.domain.notification

import dev.andre.nutritionist.domain.usecase.NotificationFeed

/**
 * Решает, о чём сообщить системным уведомлением: только о новых приглашениях и ошибках отправки.
 * Обычная очередь синхронизации не является поводом для уведомления.
 */
data class AnnouncementPlan(
    val toAnnounce: List<AppNotification>,
    /** Ключи уже показанных уведомлений, которые всё ещё актуальны. */
    val stillAnnounced: Set<String>,
) {
    companion object {
        fun of(feed: NotificationFeed, announced: Set<String>): AnnouncementPlan {
            val alerting = feed.items.filter { notification ->
                when (notification) {
                    is AppNotification.CoachInvite -> true
                    is AppNotification.SyncProblem -> notification.failedCount > 0
                }
            }
            val keys = alerting.map { it.key }.toSet()
            // Без ответа сервера нельзя считать прежние приглашения исчезнувшими.
            val unknownInvites = if (feed.invitesUnavailable) {
                announced.filter { it.startsWith(INVITE_PREFIX) }.toSet()
            } else {
                emptySet()
            }
            return AnnouncementPlan(
                toAnnounce = alerting.filter { it.key !in announced },
                stillAnnounced = announced.intersect(keys) + unknownInvites,
            )
        }

        private const val INVITE_PREFIX = "invite:"
    }
}
