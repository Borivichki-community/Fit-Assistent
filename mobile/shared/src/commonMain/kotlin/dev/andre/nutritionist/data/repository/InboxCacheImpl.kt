package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.InboxEventDao
import dev.andre.nutritionist.data.local.entity.InboxEventEntity
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachingEvent
import dev.andre.nutritionist.domain.model.CoachingEventId
import dev.andre.nutritionist.domain.model.CoachingEventType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.InboxCache
import dev.andre.nutritionist.domain.usecase.InboxEntry
import kotlinx.coroutines.withContext
import kotlin.time.Instant

class InboxCacheImpl(
    private val dao: InboxEventDao,
    private val dispatchers: CoroutineDispatchers,
) : InboxCache {

    override suspend fun visible(userId: UserId): List<InboxEntry> = withContext(dispatchers.io) {
        dao.getVisible(userId.raw).map { it.toEntry(userId) }
    }

    override suspend fun hidden(userId: UserId): Set<CoachingEventId> = withContext(dispatchers.io) {
        dao.getHiddenIds(userId.raw).mapTo(HashSet()) { CoachingEventId(it) }
    }

    override suspend fun replace(userId: UserId, entries: List<InboxEntry>): Unit = withContext(dispatchers.io) {
        dao.replaceVisible(userId.raw, entries.map { it.toEntity(userId) })
    }

    override suspend fun hide(userId: UserId, ids: List<CoachingEventId>): Unit = withContext(dispatchers.io) {
        ids.map { it.raw }.chunked(HIDE_BATCH).forEach { dao.hide(userId.raw, it) }
    }

    private fun InboxEntry.toEntity(userId: UserId) = InboxEventEntity(
        userId = userId.raw,
        eventId = event.id.raw,
        type = event.type.name,
        linkId = event.linkId.raw,
        coachId = event.coachId.raw,
        studentId = event.studentId.raw,
        actorId = event.actorId.raw,
        planTitle = event.planTitle,
        note = event.note,
        createdAtEpoch = event.createdAt.toEpochMilliseconds(),
        counterpartName = counterpartName,
    )

    private fun InboxEventEntity.toEntry(viewer: UserId) = InboxEntry(
        event = CoachingEvent(
            id = CoachingEventId(eventId),
            type = CoachingEventType.entries.firstOrNull { it.name == type } ?: CoachingEventType.UNSPECIFIED,
            linkId = CoachLinkId(linkId),
            coachId = UserId(coachId),
            studentId = UserId(studentId),
            actorId = UserId(actorId),
            planTitle = planTitle,
            note = note,
            createdAt = Instant.fromEpochMilliseconds(createdAtEpoch),
        ),
        counterpartName = counterpartName,
        viewerIsCoach = coachId == viewer.raw,
        isOwnAction = actorId == viewer.raw,
        isUnread = false,
        awaitsAnswer = false,
    )

    private companion object {
        /** Ограничение SQLite на число параметров запроса с запасом. */
        const val HIDE_BATCH = 500
    }
}
