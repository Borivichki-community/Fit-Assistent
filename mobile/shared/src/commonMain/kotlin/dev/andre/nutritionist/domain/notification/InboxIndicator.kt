package dev.andre.nutritionist.domain.notification

import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update

/**
 * Состояние точки на колокольчике: есть ли чужое событие новее просмотренного. Один экземпляр на приложение,
 * поэтому открытие входящих гасит точку на всех экранах сразу.
 */
class InboxIndicator(
    private val coachingRepository: CoachingRepository,
    private val settingsRepository: AppSettingsRepository,
) {
    private val newestIncoming = MutableStateFlow<Map<UserId, Long>>(emptyMap())

    fun hasUnread(userId: UserId): Flow<Boolean> =
        combine(newestIncoming, settingsRepository.settings) { newest, settings ->
            (newest[userId] ?: 0L) > (settings.inboxSeenAt[userId.raw] ?: 0L)
        }.distinctUntilChanged()

    private val checkedAt = MutableStateFlow<Map<UserId, TimeMark>>(emptyMap())

    /** Проверяет ленту, только если прошлая проверка была давно: экранов с колокольчиком несколько. */
    suspend fun refreshIfStale(userId: UserId) {
        val last = checkedAt.value[userId]
        if (last != null && last.elapsedNow() < STALE_AFTER) return
        checkedAt.update { it + (userId to TimeSource.Monotonic.markNow()) }
        refresh(userId)
    }

    /** Без сети состояние остаётся прежним. */
    suspend fun refresh(userId: UserId) {
        val result = coachingRepository.getEvents()
        result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        val events = result.getOrNull() ?: return
        val newest = events.filter { it.actorId != userId }
            .maxOfOrNull { it.createdAt.toEpochMilliseconds() } ?: 0L
        newestIncoming.update { it + (userId to newest) }
    }

    private companion object {
        val STALE_AFTER = 55.seconds
    }

    suspend fun markSeen(userId: UserId, upToEpochMs: Long) {
        settingsRepository.update { settings ->
            val seen = maxOf(upToEpochMs, settings.inboxSeenAt[userId.raw] ?: 0L)
            settings.copy(inboxSeenAt = settings.inboxSeenAt + (userId.raw to seen))
        }
    }
}
