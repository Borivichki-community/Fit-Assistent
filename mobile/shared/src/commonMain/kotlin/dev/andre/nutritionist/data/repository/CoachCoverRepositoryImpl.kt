package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.CoachCoverDao
import dev.andre.nutritionist.data.local.entity.CoachCoverEntity
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CoachCover
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.isPendingUpload
import dev.andre.nutritionist.domain.model.pendingImageId
import dev.andre.nutritionist.domain.repository.CoachCoverRepository
import dev.andre.nutritionist.domain.repository.PhotoCache
import dev.andre.nutritionist.domain.repository.SavedCoachCover
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.domain.sync.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

class CoachCoverRepositoryImpl(
    private val dao: CoachCoverDao,
    private val social: SocialRepository,
    private val dispatchers: CoroutineDispatchers,
    /** Своя картинка видна сразу: кэш фото отдаёт её по временному номеру. */
    private val photoCache: PhotoCache? = null,
    private val syncScheduler: SyncScheduler? = null,
) : CoachCoverRepository {

    override suspend fun saved(userId: UserId): SavedCoachCover? = withContext(dispatchers.io) {
        dao.get(userId.raw)?.toSaved()
    }

    override suspend fun choose(userId: UserId, cover: CoachCover): SavedCoachCover = withContext(dispatchers.io) {
        dao.put(CoachCoverEntity(userId.raw, CoachCover.encode(cover), pendingSync = true))
        send(userId)
        current(userId)
    }

    override suspend fun choosePicture(userId: UserId, content: ByteArray): SavedCoachCover =
        withContext(dispatchers.io) {
            val local = CoachCover.Picture(pendingImageId(content))
            photoCache?.write(local.imageId, content)
            dao.put(CoachCoverEntity(userId.raw, CoachCover.encode(local), pendingPicture = content, pendingSync = true))
            send(userId)
            current(userId)
        }

    override suspend fun reconcile(userId: UserId, server: CoachCover): SavedCoachCover =
        withContext(dispatchers.io) {
            val local = dao.get(userId.raw)
            if (local != null && local.pendingSync) {
                local.toSaved()
            } else {
                dao.put(CoachCoverEntity(userId.raw, CoachCover.encode(server)))
                SavedCoachCover(server, isPending = false)
            }
        }

    override suspend fun syncPending(userId: UserId): Result<Unit> = withContext(dispatchers.io) {
        if (dao.get(userId.raw)?.pendingSync != true) return@withContext Result.success(Unit)
        if (send(userId)) Result.success(Unit) else Result.failure(IllegalStateException("Coach cover is not sent"))
    }

    /**
     * Отправляет неотправленный выбор. Принятым считается, только если сервер вернул тот же фон:
     * старый сервер поле не знает и отвечает обычным фоном — тогда выбор ждёт обновления сервера.
     */
    private suspend fun send(userId: UserId): Boolean {
        val pending = dao.get(userId.raw)?.takeIf { it.pendingSync } ?: return true
        val picture = pending.pendingPicture
        val result = if (picture != null) social.uploadMyCoachCover(picture) else social.setMyCoachCover(CoachCover.decode(pending.cover))
        result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        val accepted = result.getOrNull()?.coachCover?.takeIf { sent ->
            if (picture != null) {
                sent is CoachCover.Picture && !sent.imageId.isPendingUpload
            } else {
                CoachCover.encode(sent) == pending.cover
            }
        }
        if (accepted == null) {
            syncScheduler?.scheduleDiarySync()
            return false
        }
        if (picture != null && accepted is CoachCover.Picture) photoCache?.write(accepted.imageId, picture)
        dao.markSent(userId.raw, chosen = pending.cover, sent = CoachCover.encode(accepted))
        return true
    }

    private suspend fun current(userId: UserId): SavedCoachCover =
        requireNotNull(dao.get(userId.raw)) { "Coach cover was just saved" }.toSaved()

    private fun CoachCoverEntity.toSaved() = SavedCoachCover(CoachCover.decode(cover), pendingSync)
}
