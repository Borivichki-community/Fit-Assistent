package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.ProfileDao
import dev.andre.nutritionist.data.mapper.ProfileEntityMapper.toDomain
import dev.andre.nutritionist.data.mapper.ProfileEntityMapper.toEntity
import dev.andre.nutritionist.data.remote.ProfileRemoteDataSource
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.sync.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class ProfileRepositoryImpl(
    private val dao: ProfileDao,
    private val remoteDataSource: ProfileRemoteDataSource,
    private val dispatchers: CoroutineDispatchers,
    private val syncScheduler: SyncScheduler? = null,
) : ProfileRepository {

    override fun observeProfile(userId: UserId): Flow<Profile?> =
        dao.observeProfile(userId.raw)
            .map { entity -> entity?.toDomain() }
            .flowOn(dispatchers.io)

    override suspend fun getProfile(userId: UserId): Profile? =
        withContext(dispatchers.io) {
            val localEntity = dao.getProfile(userId.raw)
            if (localEntity != null) {
                return@withContext localEntity.toDomain()
            }

            remoteDataSource.getProfile(userId)
                .onSuccess { remoteProfile ->
                    dao.insertOrReplace(remoteProfile.toEntity())
                }
                .getOrNull()
        }

    override suspend fun refreshProfile(userId: UserId): Result<Unit> =
        withContext(dispatchers.io) {
            // Неотправленное изменение сначала уходит на сервер: свежий ответ не должен его стереть.
            if (dao.getProfile(userId.raw)?.pendingSync == true) return@withContext syncPendingProfile(userId)
            remoteDataSource.getProfile(userId)
                .mapCatching { remoteProfile ->
                    dao.insertOrReplace(remoteProfile.toEntity())
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                }
        }

    override suspend fun updateProfile(profile: Profile): Result<Profile> =
        withContext(dispatchers.io) {
            val change = profile.copy(isPendingSync = false)
            remoteDataSource.updateProfile(change)
                .mapCatching { updatedProfile ->
                    // Гарантируем немедленное сохранение в локальный Room-кэш (offline-first)
                    dao.insertOrReplace(updatedProfile.toEntity())
                    updatedProfile
                }
                .recoverCatching { error ->
                    // Отказ сервера по существу остаётся ошибкой, без связи изменение ждёт отправки.
                    if (error !is DomainError.NetworkUnavailable) throw error
                    val pending = change.copy(isPendingSync = true)
                    dao.insertOrReplace(pending.toEntity())
                    syncScheduler?.scheduleDiarySync()
                    pending
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                }
        }

    override suspend fun syncPendingProfile(userId: UserId): Result<Unit> =
        withContext(dispatchers.io) {
            val local = dao.getProfile(userId.raw)?.takeIf { it.pendingSync }
                ?: return@withContext Result.success(Unit)
            remoteDataSource.updateProfile(local.toDomain().copy(isPendingSync = false))
                .mapCatching { sent ->
                    // Пока шла отправка, профиль могли изменить снова: тогда в очереди остаётся новая версия.
                    if (dao.getProfile(userId.raw) == local) dao.insertOrReplace(sent.toEntity())
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    // Сервер никогда не примет такие данные: очередь снимается, следующее обновление вернёт серверные.
                    if (error is DomainError.ValidationError && dao.getProfile(userId.raw) == local) {
                        dao.insertOrReplace(local.copy(pendingSync = false))
                    }
                }
        }
}
