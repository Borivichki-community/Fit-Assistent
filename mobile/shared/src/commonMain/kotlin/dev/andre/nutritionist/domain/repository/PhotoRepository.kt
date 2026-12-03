package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.domain.model.UserId

interface PhotoRepository {
    /** Содержимое фото из локального кэша или с сервера. */
    suspend fun load(ref: PhotoRef): Result<ByteArray>

    /**
     * Заменяет фото карточки. Пустое содержимое удаляет фото.
     * Возвращает идентификатор нового фото или null, если фото удалено.
     */
    suspend fun upload(target: PhotoTarget, content: ByteArray): Result<ImageId?>

    /** Фото своего профиля, известное без сети; null, если на устройстве о нём ничего нет. */
    suspend fun savedAvatar(userId: UserId): SavedAvatar? = null

    /** Запоминает фото профиля, полученное с сервера. */
    suspend fun rememberAvatar(userId: UserId, imageId: ImageId?) = Unit

    /** Отправляет фото профиля, выбранное без связи. */
    suspend fun syncPendingAvatar(userId: UserId): Result<Unit> = Result.success(Unit)

    /** Фото продукта или рецепта, выбранное без связи; null, если очереди для карточки нет. */
    suspend fun pendingCardPhoto(target: PhotoTarget): PendingCardPhoto? = null

    /** Отправляет фото карточек, выбранные без связи. */
    suspend fun syncPendingCardPhotos(): Result<Unit> = Result.success(Unit)

    /** То же сразу после сохранения карточки: долгая отправка не задерживает подтверждение. */
    suspend fun sendNewCardPhotos() {
        syncPendingCardPhotos()
    }

    /** Переносит ждущее фото на новый номер карточки; false, когда переносить нечего. */
    suspend fun movePendingCardPhoto(from: PhotoTarget, to: PhotoTarget): Boolean = false

    /** Отправляет фото новой карточки уже под номером сохранённой. */
    suspend fun adoptCardPhoto(from: PhotoTarget, to: PhotoTarget): Result<ImageId?> =
        Result.success(null)

    /** Забывает фото, выбранное для так и не сохранённой карточки. */
    suspend fun discardPendingCardPhoto(target: PhotoTarget) = Unit
}

/** [imageId] равен null, когда без связи удалили фото. */
data class PendingCardPhoto(val imageId: ImageId?)

/** Фото карточек, ждущие отправки; пустое содержимое означает удаление. */
interface PendingPhotoStore {
    suspend fun read(target: PhotoTarget): ByteArray?

    suspend fun write(target: PhotoTarget, content: ByteArray?)

    suspend fun targets(): List<PhotoTarget>
}

/** [imageId] равен null, когда фото нет; [isPending] — выбор ещё не отправлен на сервер. */
data class SavedAvatar(val imageId: ImageId?, val isPending: Boolean)

/** Своё фото профиля на устройстве: переживает очистку кэша и работу без сети. */
interface AvatarStore {
    suspend fun read(userId: UserId): StoredAvatar?

    suspend fun write(userId: UserId, avatar: StoredAvatar)
}

/**
 * [imageId] — последнее известное фото на сервере; [pending] — выбранное без связи и ещё не отправленное
 * (пустое содержимое означает удаление).
 */
class StoredAvatar(val imageId: ImageId?, val pending: ByteArray? = null)

/** Подготовка выбранного на устройстве изображения к отправке. */
interface PhotoProcessor {
    /** JPEG с учётом поворота снимка, уменьшенный до допустимого серверу размера. */
    suspend fun prepareJpeg(sourceUri: String): Result<ByteArray>
}

/** Файловый кэш фотографий; очищается вместе с остальным локальным кэшем. */
interface PhotoCache {
    suspend fun read(id: ImageId): ByteArray?

    suspend fun write(id: ImageId, content: ByteArray)
}
