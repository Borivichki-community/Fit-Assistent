package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.CoachingEventId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.usecase.InboxEntry

/** Локальная копия ленты уведомлений: открывается без сети и помнит удалённое пользователем. */
interface InboxCache {
    /** Сохранённые и не удалённые уведомления от новых к старым, без отметок «новое» и кнопок ответа. */
    suspend fun visible(userId: UserId): List<InboxEntry>

    suspend fun hidden(userId: UserId): Set<CoachingEventId>

    /** Заменяет сохранённую копию тем, что сейчас показывает сервер. */
    suspend fun replace(userId: UserId, entries: List<InboxEntry>)

    suspend fun hide(userId: UserId, ids: List<CoachingEventId>)
}
