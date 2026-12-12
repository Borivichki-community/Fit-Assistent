package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.CoachCover
import dev.andre.nutritionist.domain.model.UserId

/** Фон шапки, как его показывать; [isPending] — выбран на телефоне и ещё не принят сервером. */
data class SavedCoachCover(
    val cover: CoachCover,
    val isPending: Boolean,
)

/**
 * Фон шапки своей карточки тренера. Выбор сразу сохраняется на телефоне и уходит на сервер сразу или позже:
 * без связи и на старом сервере, который фона ещё не знает, выбор не теряется.
 */
interface CoachCoverRepository {
    /** Фон, выбранный на этом телефоне; null — здесь ничего не выбирали. */
    suspend fun saved(userId: UserId): SavedCoachCover?

    /** Готовый градиент или уже загруженная своя картинка. */
    suspend fun choose(userId: UserId, cover: CoachCover): SavedCoachCover

    /** Новая своя картинка (JPEG). */
    suspend fun choosePicture(userId: UserId, content: ByteArray): SavedCoachCover

    /** Фон с сервера: запоминается, если на телефоне нет неотправленного выбора. Возвращает, что показывать. */
    suspend fun reconcile(userId: UserId, server: CoachCover): SavedCoachCover

    /** Отправляет фон, выбранный без связи. */
    suspend fun syncPending(userId: UserId): Result<Unit>
}
