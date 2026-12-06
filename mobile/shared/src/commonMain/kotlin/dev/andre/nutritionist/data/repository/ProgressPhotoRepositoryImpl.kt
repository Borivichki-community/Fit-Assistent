package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.remote.grpc.ProgressPhotoGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.ProgressPhotoProto
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.ProgressAlbum
import dev.andre.nutritionist.domain.model.ProgressPhoto
import dev.andre.nutritionist.domain.model.ProgressPose
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.repository.PhotoCache
import dev.andre.nutritionist.domain.repository.ProgressPhotoQueue
import dev.andre.nutritionist.domain.repository.ProgressPhotoRepository
import dev.andre.nutritionist.domain.sync.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

class ProgressPhotoRepositoryImpl(
    private val client: ProgressPhotoGrpcServiceClient,
    private val dispatchers: CoroutineDispatchers,
    private val queue: ProgressPhotoQueue? = null,
    private val cache: PhotoCache? = null,
    private val userIdProvider: UserIdProvider? = null,
    private val syncScheduler: SyncScheduler? = null,
) : ProgressPhotoRepository {

    override suspend fun album(userId: UserId): Result<ProgressAlbum> = withContext(dispatchers.io) {
        val owner = owner()?.takeIf { it == userId }
        val remote = runCatching {
            val album = client.list(userId.raw)
            ProgressAlbum(album.photos.mapNotNull { it.toDomain() }, album.sharedWithCoach)
        }.onFailure { if (it is CancellationException) throw it }
        if (owner == null || queue == null) return@withContext remote
        remote.fold(
            onSuccess = { album ->
                queue.saveAlbum(owner, album)
                Result.success(withQueued(owner, album))
            },
            // Без связи свой список собирается из последнего известного и ещё не отправленных фото.
            onFailure = { error ->
                val known = queue.lastAlbum(owner)
                val queued = queue.queued(owner)
                if (known == null && queued.isEmpty()) Result.failure(error) else Result.success(withQueued(owner, known ?: ProgressAlbum()))
            },
        )
    }

    override suspend fun add(photo: ProgressPhoto, content: ByteArray): Result<Unit> = withContext(dispatchers.io) {
        val owner = owner()
        try {
            client.add(ProgressPhotoProto(photo.id.raw, photo.day.toString(), photo.pose.ordinal + 1), content)
            Result.success(Unit)
        } catch (offline: DomainError.NetworkUnavailable) {
            if (owner == null || queue == null) {
                Result.failure(offline)
            } else {
                // Фото ждёт связи на устройстве и уходит фоновой синхронизацией с тем же номером.
                queue.put(owner, photo, content)
                cache?.write(photo.id, content)
                syncScheduler?.scheduleDiarySync()
                Result.success(Unit)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    override suspend fun delete(id: ImageId): Result<Unit> = withContext(dispatchers.io) {
        val owner = owner()
        // Фото, которое ещё не ушло, достаточно убрать с устройства.
        if (owner != null && queue?.queued(owner)?.any { it.id == id } == true) {
            queue.remove(owner, id)
            return@withContext Result.success(Unit)
        }
        runCatching { client.delete(id.raw) }.onFailure { if (it is CancellationException) throw it }
    }

    override suspend fun syncPending(): Result<Unit> = withContext(dispatchers.io) {
        val owner = owner()
        val waiting = queue
        if (owner == null || waiting == null) return@withContext Result.success(Unit)
        try {
            for (photo in waiting.queued(owner)) {
                val content = waiting.read(owner, photo.id)
                if (content == null) {
                    waiting.remove(owner, photo.id)
                    continue
                }
                try {
                    client.add(ProgressPhotoProto(photo.id.raw, photo.day.toString(), photo.pose.ordinal + 1), content)
                    waiting.remove(owner, photo.id)
                } catch (refused: DomainError.ValidationError) {
                    // Отвергнутое сервером фото повторять бессмысленно.
                    waiting.remove(owner, photo.id)
                }
            }
            Result.success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private fun owner(): UserId? = userIdProvider?.getUserId()

    private suspend fun withQueued(owner: UserId, album: ProgressAlbum): ProgressAlbum {
        val waiting = queue?.queued(owner).orEmpty().filter { pending -> album.photos.none { it.id == pending.id } }
        return album.copy(photos = waiting + album.photos)
    }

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
