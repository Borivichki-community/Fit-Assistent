package dev.andre.nutritionist.data.repository

import com.budgetntr.proto.recipe.v1.ListProgressRequest
import com.budgetntr.proto.recipe.v1.ProgressEntryProto
import com.budgetntr.proto.recipe.v1.SaveProgressEntryRequest
import dev.andre.nutritionist.data.local.dao.ProgressDao
import dev.andre.nutritionist.data.local.entity.ProgressEntryEntity
import dev.andre.nutritionist.data.remote.grpc.ProgressGrpcServiceClient
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ProgressEntry
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.ProgressRepository
import dev.andre.nutritionist.domain.sync.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

class ProgressRepositoryImpl(
    private val dao: ProgressDao,
    private val client: ProgressGrpcServiceClient,
    private val dispatchers: CoroutineDispatchers,
    private val syncScheduler: SyncScheduler? = null,
) : ProgressRepository {

    override fun observe(userId: UserId): Flow<List<ProgressEntry>> =
        // Удалённый без связи день ждёт отправки пустой строкой: на экране его нет.
        dao.observe(userId.raw).map { entities -> entities.map { it.toDomain() }.filterNot { it.isEmpty } }

    override suspend fun save(userId: UserId, entry: ProgressEntry): Result<Unit> = withContext(dispatchers.io) {
        try {
            dao.upsert(entry.toEntity(userId, SyncStatus.PENDING))
            syncScheduler?.scheduleDiarySync()
            Result.success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    override suspend fun refresh(userId: UserId, from: LocalDate, to: LocalDate): Result<Unit> =
        withContext(dispatchers.io) {
            try {
                val response = client.list(ListProgressRequest(userId.raw, from.toString(), to.toString()))
                val entities = response.entries.map { it.toDomain().toEntity(userId, SyncStatus.SYNCED) }
                dao.replaceSynced(userId.raw, from.toString(), to.toString(), entities)
                Result.success(Unit)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // Клиент закрыл дневник или прекратил связь: сохранённое тренером больше не показывается.
                if (failure is DomainError.Forbidden) dao.deleteSynced(userId.raw, from.toString(), to.toString())
                Result.failure(failure)
            }
        }

    override suspend fun syncPending(userId: UserId): Result<Unit> = withContext(dispatchers.io) {
        try {
            for (entity in dao.getPending(userId.raw)) {
                val entry = entity.toDomain()
                try {
                    client.save(SaveProgressEntryRequest(entry.toProto()))
                } catch (rejected: DomainError.ValidationError) {
                    // Отвергнутые значения не станут верными при повторе: день остаётся только на устройстве.
                }
                dao.settle(entity, isRemoved = entry.isEmpty, syncedStatus = SyncStatus.SYNCED.name)
            }
            Result.success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    private fun ProgressEntry.toEntity(userId: UserId, status: SyncStatus) = ProgressEntryEntity(
        userId = userId.raw,
        day = day.toString(),
        weightKg = weightKg,
        waistCm = waistCm,
        hipsCm = hipsCm,
        chestCm = chestCm,
        comment = comment,
        syncStatus = status.name,
    )

    private fun ProgressEntryEntity.toDomain() =
        ProgressEntry(LocalDate.parse(day), weightKg, waistCm, hipsCm, chestCm, comment)

    private fun ProgressEntry.toProto() =
        ProgressEntryProto(day.toString(), weightKg, waistCm, hipsCm, chestCm, comment)

    private fun ProgressEntryProto.toDomain() =
        ProgressEntry(LocalDate.parse(day), weightKg, waistCm, hipsCm, chestCm, comment)
}
