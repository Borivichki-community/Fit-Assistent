package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.ProgressAlbum
import dev.andre.nutritionist.domain.model.ProgressPhoto
import dev.andre.nutritionist.domain.model.UserId

/** Фото прогресса хранятся на сервере; для действий с ними нужна связь. */
interface ProgressPhotoRepository {
    suspend fun album(userId: UserId): Result<ProgressAlbum>

    /** Повтор с тем же номером фото не добавляет второе. */
    suspend fun add(photo: ProgressPhoto, content: ByteArray): Result<Unit>

    suspend fun delete(id: ImageId): Result<Unit>

    suspend fun setSharedWithCoach(shared: Boolean): Result<Unit>

    /** Отправляет фото, добавленные без связи; без связи они остаются в очереди. */
    suspend fun syncPending(): Result<Unit> = Result.success(Unit)
}

/**
 * Фото прогресса, выбранные без связи, и последний известный список с сервера.
 * Лежит в файлах приложения: очистка кэша неотправленное фото не уничтожает.
 */
interface ProgressPhotoQueue {
    suspend fun queued(owner: UserId): List<ProgressPhoto>

    suspend fun put(owner: UserId, photo: ProgressPhoto, content: ByteArray)

    suspend fun read(owner: UserId, id: ImageId): ByteArray?

    suspend fun remove(owner: UserId, id: ImageId)

    /** Последний список, полученный с сервера; null, если его ещё не было. */
    suspend fun lastAlbum(owner: UserId): ProgressAlbum?

    suspend fun saveAlbum(owner: UserId, album: ProgressAlbum)
}
