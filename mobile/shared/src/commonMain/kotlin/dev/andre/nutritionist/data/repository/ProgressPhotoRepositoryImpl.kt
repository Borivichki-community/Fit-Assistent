package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.remote.grpc.ProgressPhotoGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.ProgressPhotoProto
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.ProgressAlbum
import dev.andre.nutritionist.domain.model.ProgressPhoto
import dev.andre.nutritionist.domain.model.ProgressPose
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.ProgressPhotoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

class ProgressPhotoRepositoryImpl(
    private val client: ProgressPhotoGrpcServiceClient,
    private val dispatchers: CoroutineDispatchers,
) : ProgressPhotoRepository {

    override suspend fun album(userId: UserId): Result<ProgressAlbum> = call {
        val album = client.list(userId.raw)
        ProgressAlbum(album.photos.mapNotNull { it.toDomain() }, album.sharedWithCoach)
    }

    override suspend fun add(photo: ProgressPhoto, content: ByteArray): Result<Unit> = call {
        client.add(ProgressPhotoProto(photo.id.raw, photo.day.toString(), photo.pose.ordinal + 1), content)
    }

    override suspend fun delete(id: ImageId): Result<Unit> = call { client.delete(id.raw) }

    override suspend fun setSharedWithCoach(shared: Boolean): Result<Unit> = call { client.setSharing(shared) }

    /** Фото с незнакомым ракурсом или датой пропускается: его пока нечем показать. */
    private fun ProgressPhotoProto.toDomain(): ProgressPhoto? {
        val known = ProgressPose.entries.getOrNull(pose - 1) ?: return null
        val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return null
        return ProgressPhoto(ImageId(id), date, known)
    }

    private suspend fun <T> call(block: suspend () -> T): Result<T> = withContext(dispatchers.io) {
        runCatching { block() }.onFailure { if (it is CancellationException) throw it }
    }
}
