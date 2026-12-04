package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.MealRecordDao
import dev.andre.nutritionist.data.mapper.MealRecordEntityMapper.toDomain
import dev.andre.nutritionist.data.mapper.MealRecordEntityMapper.toEntity
import dev.andre.nutritionist.data.remote.DiaryRemoteDataSource
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.sync.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

class DiaryRepositoryImpl(
    private val dao: MealRecordDao,
    private val remoteDataSource: DiaryRemoteDataSource,
    private val dispatchers: CoroutineDispatchers,
    private val userIdProvider: UserIdProvider,
    private val syncScheduler: SyncScheduler? = null,
) : DiaryRepository {

    private fun currentOwner(): String? = userIdProvider.getUserId()?.raw?.takeIf { it.isNotBlank() }

    private fun requireOwner(): String =
        currentOwner() ?: throw DomainError.Unauthorized("Войдите в аккаунт, чтобы вести дневник")

    override suspend fun addEntry(record: MealRecord): Result<MealRecord> =
        withContext(dispatchers.io) {
            runCatching {
                val owner = requireOwner()
                // a. Create entity with PENDING status
                val pendingRecord = record.copy(syncStatus = SyncStatus.PENDING)
                // b. Save immediately to Room local DB -> UI updates instantly via Flow
                dao.insert(pendingRecord.toEntity(owner))

                // c. Attempt to send to remote diary-service; a slow link must not keep the screen waiting,
                // the record is sent later with the same idempotency key
                val remoteResult = sendWithoutWaiting { remoteDataSource.addEntry(pendingRecord) }

                // d. If remote call succeeded -> update Room status to SYNCED
                if (remoteResult.isSuccess) {
                    val syncedRecord = pendingRecord.copy(syncStatus = SyncStatus.SYNCED)
                    dao.markSynced(owner, pendingRecord.id.raw)
                    syncedRecord
                } else {
                    val error = remoteResult.exceptionOrNull()
                    if (error is CancellationException) throw error
                    // e. If network failed -> record stays PENDING and schedule background sync
                    syncScheduler?.scheduleDiarySync()
                    pendingRecord
                }
            }
        }

    override suspend fun updateEntry(record: MealRecord): Result<MealRecord> =
        withContext(dispatchers.io) {
            runCatching {
                val owner = requireOwner()
                val existing = dao.getById(owner, record.id.raw)
                val effectiveKey = existing?.idempotencyKey?.let(::IdempotencyKey) ?: record.idempotencyKey
                val updatedPending = record.copy(idempotencyKey = effectiveKey, syncStatus = SyncStatus.PENDING)
                dao.insert(updatedPending.toEntity(owner))

                val remoteResult = sendWithoutWaiting { remoteDataSource.updateEntry(updatedPending) }
                if (remoteResult.isSuccess) {
                    val synced = updatedPending.copy(syncStatus = SyncStatus.SYNCED)
                    dao.markSynced(owner, updatedPending.id.raw)
                    synced
                } else {
                    val error = remoteResult.exceptionOrNull()
                    if (error is CancellationException) throw error
                    syncScheduler?.scheduleDiarySync()
                    updatedPending
                }
            }
        }

    override suspend fun getEntryById(id: MealRecordId): MealRecord? =
        withContext(dispatchers.io) {
            val owner = currentOwner() ?: return@withContext null
            dao.getById(owner, id.raw)?.takeIf { !it.isDeleted }?.toDomain()
        }

    // Владелец определяется при каждой подписке: после смены аккаунта экран подписывается заново.
    override fun observeDailyRecords(fromEpochMs: Long, toEpochMs: Long): Flow<List<MealRecord>> =
        flow {
            val owner = currentOwner()
            if (owner == null) {
                emit(emptyList())
            } else {
                emitAll(dao.getDailyRecordsFlow(owner, fromEpochMs, toEpochMs))
            }
        }
            .map { list -> list.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override suspend fun getDailyRecords(fromEpochMs: Long, toEpochMs: Long): Result<List<MealRecord>> =
        withContext(dispatchers.io) {
            runCatching { ownRecords(currentOwner(), fromEpochMs, toEpochMs) }
        }

    override suspend fun getRange(
        fromIso: String,
        untilIso: String,
        targetUserId: UserId?,
        timeZone: String,
    ): Result<List<MealRecord>> =
        withContext(dispatchers.io) {
            val tz = runCatching { TimeZone.of(timeZone) }.getOrElse { TimeZone.UTC }
            val fromDate = runCatching { LocalDate.parse(fromIso) }.getOrElse {
                return@withContext Result.failure(
                    DomainError.ValidationError(field = "fromIso", reason = "Invalid ISO date: $fromIso"),
                )
            }
            val untilDate = runCatching { LocalDate.parse(untilIso) }.getOrElse {
                return@withContext Result.failure(
                    DomainError.ValidationError(field = "untilIso", reason = "Invalid ISO date: $untilIso"),
                )
            }
            if (fromDate > untilDate) {
                return@withContext Result.failure(
                    DomainError.ValidationError(field = "dateRange", reason = "fromIso must be on or before untilIso"),
                )
            }

            val owner = currentOwner()
            val fromEpochMs = fromDate.atStartOfDayIn(tz).toEpochMilliseconds()
            val toEpochMs = untilDate.plus(1, DateTimeUnit.DAY).atStartOfDayIn(tz).toEpochMilliseconds() - 1L
            // Запомнено до запроса: пропавшее из ответа удалили на сервере, а не добавили, пока он шёл.
            val sentBefore = if (targetUserId == null) {
                ownRecords(owner, fromEpochMs, toEpochMs).filter { it.syncStatus == SyncStatus.SYNCED }.map { it.id.raw }
            } else {
                emptyList()
            }
            val remoteResult = remoteDataSource.getRange(
                fromIso = fromIso,
                untilIso = untilIso,
                timeZone = tz.id,
                targetUserId = targetUserId,
            )

            if (targetUserId != null) {
                return@withContext remoteResult
            }

            // Аккаунт сменился, пока шёл запрос: чужой ответ и чужой локальный дневник не смешиваем.
            if (owner != currentOwner()) {
                return@withContext Result.failure(DomainError.Unauthorized("Аккаунт изменился, повторите запрос"))
            }

            remoteResult.fold(
                onSuccess = { remoteRecords ->
                    if (owner != null) claim(owner, remoteRecords.map { it.id.raw })
                    val deletedIds = owner?.let { dao.getDeletedIds(it) }.orEmpty().toHashSet()
                    val pendingLocal = ownRecords(owner, fromEpochMs, toEpochMs)
                        .filter { it.syncStatus == SyncStatus.PENDING && it.id.raw !in deletedIds }
                    val filteredRemote = remoteRecords.filterNot { it.id.raw in deletedIds }
                    if (owner != null) {
                        forgetRemoved(owner, sentBefore - remoteRecords.mapTo(HashSet()) { it.id.raw })
                        keepForOffline(owner, filteredRemote)
                    }
                    val mergedById = LinkedHashMap<String, MealRecord>(filteredRemote.size + pendingLocal.size)
                    for (record in filteredRemote) {
                        mergedById[record.id.raw] = record
                    }
                    for (record in pendingLocal) {
                        mergedById[record.id.raw] = record
                    }
                    Result.success(mergedById.values.sortedBy { it.recordedAt })
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    if (error is DomainError.Unauthorized || error is DomainError.Forbidden) {
                        Result.failure(error)
                    } else {
                        Result.success(ownRecords(owner, fromEpochMs, toEpochMs))
                    }
                },
            )
        }

    override suspend fun getPendingRecords(): List<MealRecord> =
        withContext(dispatchers.io) {
            currentOwner()?.let { dao.getPendingRecords(it) }.orEmpty().map { it.toDomain() }
        }

    override suspend fun getFailedRecords(): List<MealRecord> =
        withContext(dispatchers.io) {
            currentOwner()?.let { dao.getFailedRecords(it) }.orEmpty().map { it.toDomain() }
        }

    override suspend fun retryFailedRecords(): Result<Int> {
        withContext(dispatchers.io) {
            currentOwner()?.let {
                dao.requeueFailed(it)
                dao.requeueFailedDeletes(it)
            }
        }
        return syncPendingRecords()
    }

    override suspend fun resumeOwnRecords(): Unit = withContext(dispatchers.io) {
        val owner = currentOwner() ?: return@withContext
        claimFromServer(owner)
        // Прежние версии после пяти неудач переставали отправлять удаление: такие записи возвращаются в очередь.
        dao.requeueFailedDeletes(owner)
        if (dao.getPendingRecords(owner).isNotEmpty() || dao.getPendingDeletedRecords(owner).isNotEmpty()) {
            syncScheduler?.scheduleDiarySync()
        }
    }

    override suspend fun syncPendingRecords(): Result<Int> =
        withContext(dispatchers.io) {
            runCatching {
                var syncedCount = 0
                val owner = currentOwner() ?: return@runCatching syncedCount
                claimFromServer(owner)

                val pending = dao.getPendingRecords(owner)
                for (entity in pending) {
                    // Запись уходит только под своим аккаунтом.
                    if (currentOwner() != owner) return@runCatching syncedCount
                    // Send to remote with the EXACT SAME idempotencyKey
                    val result = remoteDataSource.pushPendingRecord(entity.toDomain())
                    if (result.isSuccess) {
                        dao.markSynced(owner, entity.id)
                        syncedCount++
                    } else {
                        val error = result.exceptionOrNull()
                        if (error is CancellationException) throw error
                    }
                }

                val pendingDeletions = dao.getPendingDeletedRecords(owner)
                for (entity in pendingDeletions) {
                    if (currentOwner() != owner) return@runCatching syncedCount
                    val result = remoteDataSource.deletePendingRecord(entity.id)
                    if (result.isSuccess) {
                        dao.deletePermanently(owner, entity.id)
                        syncedCount++
                    } else {
                        val error = result.exceptionOrNull()
                        if (error is CancellationException) throw error
                    }
                }

                syncedCount
            }
        }

    /**
     * Запись удаляется сразу в локальной базе, а на сервер удаление отправляет фоновая синхронизация.
     * Экран не ждёт сеть, и несколько удалений подряд не выстраиваются в очередь за ответами.
     */
    override suspend fun deleteEntry(id: MealRecordId): Result<Unit> =
        withContext(dispatchers.io) {
            runCatching {
                val owner = requireOwner()
                dao.markAsDeleted(owner, id.raw, SyncStatus.DELETED_PENDING.name)
                val scheduler = syncScheduler
                if (scheduler != null) {
                    scheduler.scheduleDiarySync()
                } else {
                    // Платформа без планировщика отправляет удаление сразу; неудача оставляет его в очереди.
                    val remoteResult = remoteDataSource.deletePendingRecord(id.raw)
                    remoteResult.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                    if (remoteResult.isSuccess) dao.deletePermanently(owner, id.raw)
                }
            }.onFailure { if (it is CancellationException) throw it }
        }

    private suspend fun ownRecords(owner: String?, fromEpochMs: Long, toEpochMs: Long): List<MealRecord> =
        owner?.let { dao.getDailyRecords(it, fromEpochMs, toEpochMs) }.orEmpty().map { it.toDomain() }

    /** Спрашивает у сервера, какие из записей без владельца принадлежат [owner]. */
    private suspend fun claimFromServer(owner: String) {
        val unowned = dao.getUnownedRecords()
        if (unowned.isEmpty()) return
        val zone = TimeZone.currentSystemDefault()
        fun date(epochMs: Long) = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(zone).date
        val last = date(unowned.maxOf { it.recordedAtEpoch })
        // Сервер ограничивает длину периода, поэтому идём по записям от новых к старым кусками.
        var from = date(unowned.minOf { it.recordedAtEpoch })
        while (from <= last) {
            val until = minOf(from.plus(CLAIM_WINDOW_DAYS - 1, DateTimeUnit.DAY), last)
            val remote = remoteDataSource.getRange(from.toString(), until.toString(), zone.id, null)
            remote.exceptionOrNull()?.let {
                if (it is CancellationException) throw it
                return
            }
            if (currentOwner() != owner) return
            claim(owner, remote.getOrDefault(emptyList()).map { it.id.raw })
            from = until.plus(1, DateTimeUnit.DAY)
        }
    }

    /** Убирает записи, которых на сервере больше нет, например удалённые тренером. */
    private suspend fun forgetRemoved(owner: String, ids: Collection<String>) {
        for (id in ids) {
            val local = dao.getById(owner, id)
            if (local != null && !local.isDeleted && local.syncStatus == SyncStatus.SYNCED.name) {
                dao.deletePermanently(owner, id)
            }
        }
    }

    /**
     * Сохраняет присланные сервером записи, чтобы аналитика и дневник видели их без сети.
     * Локальные правки и удаления, ещё не дошедшие до сервера, не перезаписываются.
     */
    private suspend fun keepForOffline(owner: String, remoteRecords: List<MealRecord>) {
        for (record in remoteRecords) {
            val local = dao.getById(owner, record.id.raw)
            if (local == null || (!local.isDeleted && local.syncStatus == SyncStatus.SYNCED.name)) {
                dao.insert(record.copy(syncStatus = SyncStatus.SYNCED).toEntity(owner))
            }
        }
    }

    private suspend fun claim(owner: String, remoteIds: List<String>) {
        remoteIds.chunked(CLAIM_BATCH).forEach { dao.claimUnowned(owner, it) }
    }

    private companion object {
        const val CLAIM_WINDOW_DAYS = 31
        const val CLAIM_BATCH = 500
    }
}
