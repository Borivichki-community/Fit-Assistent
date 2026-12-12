package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.DeviceProductDao
import dev.andre.nutritionist.data.local.dao.FavoriteProductDao
import dev.andre.nutritionist.data.local.dao.LocalRecipeDao
import dev.andre.nutritionist.data.local.dao.SavedRecipeDao
import dev.andre.nutritionist.data.remote.grpc.PhotoGrpcServiceClient
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.domain.repository.PhotoCache
import dev.andre.nutritionist.domain.repository.PhotoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.pendingImageId
import dev.andre.nutritionist.domain.repository.AvatarStore
import dev.andre.nutritionist.domain.repository.SavedAvatar
import dev.andre.nutritionist.domain.repository.StoredAvatar
import dev.andre.nutritionist.domain.sync.SyncScheduler
import dev.andre.nutritionist.domain.repository.PendingCardPhoto
import dev.andre.nutritionist.domain.repository.PendingPhotoStore
import dev.andre.nutritionist.domain.model.isDraft

class PhotoRepositoryImpl(
    private val client: PhotoGrpcServiceClient,
    private val cache: PhotoCache,
    private val favoriteProductDao: FavoriteProductDao,
    private val localRecipeDao: LocalRecipeDao,
    private val savedRecipeDao: SavedRecipeDao,
    private val dispatchers: CoroutineDispatchers,
    private val avatars: AvatarStore,
    private val syncScheduler: SyncScheduler? = null,
    private val pendingPhotos: PendingPhotoStore? = null,
    private val deviceProductDao: DeviceProductDao? = null,
    private val exerciseCardDao: dev.andre.nutritionist.data.local.dao.ExerciseCardDao? = null,
) : PhotoRepository {

    override suspend fun load(ref: PhotoRef): Result<ByteArray> = guarded {
        cache.read(ref.id) ?: client.download(ref).also { content ->
            require(content.isNotEmpty()) { "Photo ${ref.id.raw} is empty" }
            cache.write(ref.id, content)
        }
    }

    override suspend fun upload(target: PhotoTarget, content: ByteArray): Result<ImageId?> = guarded {
        if (target is PhotoTarget.OfUser) {
            uploadAvatar(target, content)
        } else {
            uploadCard(target, content)
        }
    }

    override suspend fun pendingCardPhoto(target: PhotoTarget): PendingCardPhoto? =
        withContext(dispatchers.io) {
            pendingPhotos?.read(target)?.let { PendingCardPhoto(showable(it)) }
        }

    override suspend fun syncPendingCardPhotos(): Result<Unit> = guarded {
        val store = pendingPhotos ?: return@guarded
        for (target in store.targets().filterNot { it.isDraft }) {
            val content = store.read(target) ?: continue
            val sent = try {
                Result.success(send(target, content))
            } catch (offline: DomainError.NetworkUnavailable) {
                throw offline
            } catch (_: DomainError.NotFound) {
                // Самой карточки на сервере ещё нет: фото ждёт, пока она туда дойдёт.
                continue
            } catch (refused: DomainError) {
                // Отвергнутое сервером фото повторять бессмысленно: остаётся прежнее.
                Result.failure(refused)
            }
            // Пока шла отправка, могли выбрать другое фото: оно остаётся в очереди.
            if (store.read(target)?.contentEquals(content) != true) continue
            sent.onSuccess { rememberLocally(target, it) }
            store.write(target, null)
        }
    }

    override suspend fun sendNewCardPhotos() {
        val sent = withTimeoutOrNull(QUICK_SEND_MILLIS) { syncPendingCardPhotos() }
        if (sent?.isSuccess != true) syncScheduler?.scheduleDiarySync()
    }

    override suspend fun movePendingCardPhoto(from: PhotoTarget, to: PhotoTarget): Boolean =
        withContext(dispatchers.io) {
            val store = pendingPhotos ?: return@withContext false
            val content = store.read(from) ?: return@withContext false
            store.write(to, content)
            store.write(from, null)
            syncScheduler?.scheduleDiarySync()
            true
        }

    override suspend fun adoptCardPhoto(from: PhotoTarget, to: PhotoTarget): Result<ImageId?> = guarded {
        val draft = pendingPhotos?.read(from)
        // Сохранение карточки могло уже перенести черновое фото: тогда оно ждёт отправки у самой карточки.
        val content = requireNotNull(draft ?: pendingPhotos?.read(to)) { "No draft photo" }
        if (draft != null) pendingPhotos?.write(from, null)
        uploadCard(to, content)
    }

    override suspend fun discardPendingCardPhoto(target: PhotoTarget) = withContext(dispatchers.io) {
        pendingPhotos?.write(target, null)
        Unit
    }

    private suspend fun uploadCard(target: PhotoTarget, content: ByteArray): ImageId? {
        // Новую карточку отправлять некуда: фото ждёт её сохранения.
        if (target.isDraft) return keepForLater(target, content, DomainError.NetworkUnavailable("draft"))
        return try {
            send(target, content).also {
                rememberLocally(target, it)
                pendingPhotos?.write(target, null)
            }
        } catch (offline: DomainError.NetworkUnavailable) {
            keepForLater(target, content, offline)
        } catch (notYetOnServer: DomainError.NotFound) {
            keepForLater(target, content, notYetOnServer)
        }
    }

    private suspend fun keepForLater(target: PhotoTarget, content: ByteArray, cause: DomainError): ImageId? {
        val store = pendingPhotos ?: throw cause
        store.write(target, content)
        syncScheduler?.scheduleDiarySync()
        return showable(content).also { rememberLocally(target, it) }
    }

    override suspend fun savedAvatar(userId: UserId): SavedAvatar? = withContext(dispatchers.io) {
        val stored = avatars.read(userId) ?: return@withContext null
        val pending = stored.pending
        if (pending == null) {
            SavedAvatar(stored.imageId, isPending = false)
        } else {
            SavedAvatar(showable(pending), isPending = true)
        }
    }

    override suspend fun rememberAvatar(userId: UserId, imageId: ImageId?) = withContext(dispatchers.io) {
        if (avatars.read(userId)?.pending == null) avatars.write(userId, StoredAvatar(imageId))
    }

    override suspend fun syncPendingAvatar(userId: UserId): Result<Unit> = guarded {
        val content = avatars.read(userId)?.pending ?: return@guarded
        val sent = try {
            StoredAvatar(send(PhotoTarget.OfUser(userId), content))
        } catch (_: DomainError.ValidationError) {
            // Отвергнутое сервером фото повторять бессмысленно: остаётся прежнее.
            StoredAvatar(avatars.read(userId)?.imageId)
        }
        // Пока шла отправка, пользователь мог выбрать другое фото: оно остаётся в очереди.
        if (avatars.read(userId)?.pending?.contentEquals(content) == true) avatars.write(userId, sent)
    }

    private suspend fun send(target: PhotoTarget, content: ByteArray): ImageId? =
        client.upload(target, content).takeIf { it.isNotBlank() }?.let(::ImageId)

    /** Без связи фото профиля остаётся на устройстве и уходит фоновой синхронизацией. */
    private suspend fun uploadAvatar(target: PhotoTarget.OfUser, content: ByteArray): ImageId? = try {
        send(target, content).also { avatars.write(target.id, StoredAvatar(it)) }
    } catch (_: DomainError.NetworkUnavailable) {
        avatars.write(target.id, StoredAvatar(avatars.read(target.id)?.imageId, pending = content))
        syncScheduler?.scheduleDiarySync()
        showable(content)
    }

    private suspend fun showable(pending: ByteArray): ImageId? {
        if (pending.isEmpty()) return null
        return pendingImageId(pending).also { cache.write(it, pending) }
    }

    /** Обновляет локальные копии карточки, чтобы «Избранное» сразу показывало новое фото. */
    private suspend fun rememberLocally(target: PhotoTarget, imageId: ImageId?) {
        when (target) {
            is PhotoTarget.OfProduct -> {
                favoriteProductDao.getById(target.id.raw)?.let {
                    favoriteProductDao.upsert(it.copy(imageId = imageId?.raw))
                }
                deviceProductDao?.getById(target.id.raw)?.let {
                    deviceProductDao.upsert(it.copy(card = it.card.copy(imageId = imageId?.raw)))
                }
            }

            is PhotoTarget.OfRecipe -> {
                localRecipeDao.getRecipeWithIngredients(target.id.raw)?.let {
                    localRecipeDao.upsertRecipeWithIngredients(
                        recipe = it.recipe.copy(imageId = imageId?.raw),
                        ingredients = it.ingredients,
                    )
                }
                savedRecipeDao.getById(target.id.raw)?.let {
                    savedRecipeDao.upsert(it.copy(imageId = imageId?.raw))
                }
            }

            is PhotoTarget.OfExercise -> exerciseCardDao?.getById(target.id.raw)?.let {
                exerciseCardDao.upsert(it.copy(imageId = imageId?.raw))
            }

            is PhotoTarget.OfUser -> Unit
        }
    }

    private suspend fun <T> guarded(block: suspend () -> T): Result<T> = withContext(dispatchers.io) {
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
