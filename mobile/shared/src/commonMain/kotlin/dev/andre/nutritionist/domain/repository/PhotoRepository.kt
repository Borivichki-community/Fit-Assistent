package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PhotoTarget

interface PhotoRepository {
    /** Содержимое фото из локального кэша или с сервера. */
    suspend fun load(ref: PhotoRef): Result<ByteArray>

    /**
     * Заменяет фото карточки. Пустое содержимое удаляет фото.
     * Возвращает идентификатор нового фото или null, если фото удалено.
     */
    suspend fun upload(target: PhotoTarget, content: ByteArray): Result<ImageId?>
}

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
