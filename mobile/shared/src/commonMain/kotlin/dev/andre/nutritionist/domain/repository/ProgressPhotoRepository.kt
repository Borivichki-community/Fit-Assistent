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
}
