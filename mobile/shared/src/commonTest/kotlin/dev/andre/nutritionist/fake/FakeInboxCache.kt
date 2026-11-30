package dev.andre.nutritionist.fake

import dev.andre.nutritionist.domain.model.CoachingEventId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.InboxCache
import dev.andre.nutritionist.domain.usecase.InboxEntry

class FakeInboxCache : InboxCache {
    // mutable by design: состояние тестового хранилища
    private val stored = mutableMapOf<UserId, List<InboxEntry>>()
    private val deleted = mutableMapOf<UserId, Set<CoachingEventId>>()

    override suspend fun visible(userId: UserId): List<InboxEntry> =
        stored[userId].orEmpty()
            .filterNot { it.event.id in deleted[userId].orEmpty() }
            .map { it.copy(isUnread = false, awaitsAnswer = false) }

    override suspend fun hidden(userId: UserId): Set<CoachingEventId> = deleted[userId].orEmpty()

    override suspend fun replace(userId: UserId, entries: List<InboxEntry>) {
        stored[userId] = entries
    }

    override suspend fun hide(userId: UserId, ids: List<CoachingEventId>) {
        deleted[userId] = deleted[userId].orEmpty() + ids
    }
}
