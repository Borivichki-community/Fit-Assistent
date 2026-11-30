package dev.andre.nutritionist.android.work

import androidx.work.BackoffPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import dev.andre.nutritionist.data.local.dao.MealRecordDao
import dev.andre.nutritionist.data.local.entity.MealRecordEntity
import dev.andre.nutritionist.data.remote.DiaryRemoteDataSource
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val OWNER = "user-owner"

class SyncDiaryWorkerTest {

    private fun testDispatchers(dispatcher: CoroutineDispatcher): CoroutineDispatchers =
        object : CoroutineDispatchers {
            override val main: CoroutineDispatcher = dispatcher
            override val io: CoroutineDispatcher = dispatcher
            override val default: CoroutineDispatcher = dispatcher
            override val unconfined: CoroutineDispatcher = dispatcher
        }

    @Test
    fun `buildWorkRequest configures CONNECTED network and EXPONENTIAL 10s backoff`() {
        val request = SyncDiaryWorker.buildWorkRequest()
        val spec = request.workSpec

        assertEquals(NetworkType.CONNECTED, spec.constraints.requiredNetworkType)
        assertEquals(BackoffPolicy.EXPONENTIAL, spec.backoffPolicy)
        assertEquals(10_000L, spec.backoffDelayDuration)
    }

    @Test
    fun `syncPendingEntries returns success immediately when no PENDING records exist`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val dao = LocalFakeMealRecordDao()
            val remote = LocalFakeDiaryRemoteDataSource()

            val result = SyncDiaryWorker.syncPendingEntries(
                mealRecordDao = dao,
                diaryRemoteDataSource = remote,
                dispatchers = testDispatchers(dispatcher),
                userIdProvider = { UserId(OWNER) },
                runAttemptCount = 0,
            )

            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(0, remote.sentRecords.size)
        }
    }

    @Test
    fun `syncPendingEntries sends PENDING records with same idempotencyKey and marks SYNCED`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val dao = LocalFakeMealRecordDao()
            dao.insert(pendingEntity(id = "rec-1", idempotencyKey = "idem-1"))
            dao.insert(pendingEntity(id = "rec-2", idempotencyKey = "idem-2"))
            val remote = LocalFakeDiaryRemoteDataSource()

            val result = SyncDiaryWorker.syncPendingEntries(
                mealRecordDao = dao,
                diaryRemoteDataSource = remote,
                dispatchers = testDispatchers(dispatcher),
                userIdProvider = { UserId(OWNER) },
                runAttemptCount = 0,
            )

            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(listOf("idem-1", "idem-2"), remote.receivedKeys)
            assertEquals(SyncStatus.SYNCED.name, dao.getById(OWNER, "rec-1")?.syncStatus)
            assertEquals(SyncStatus.SYNCED.name, dao.getById(OWNER, "rec-2")?.syncStatus)
        }
    }

    @Test
    fun `syncPendingEntries returns retry on network failure below MAX_RETRIES`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val dao = LocalFakeMealRecordDao()
            dao.insert(pendingEntity(id = "rec-1", idempotencyKey = "idem-1"))
            val remote = LocalFakeDiaryRemoteDataSource().apply {
                shouldFail = RuntimeException("Timeout")
            }

            val result = SyncDiaryWorker.syncPendingEntries(
                mealRecordDao = dao,
                diaryRemoteDataSource = remote,
                dispatchers = testDispatchers(dispatcher),
                userIdProvider = { UserId(OWNER) },
                runAttemptCount = SyncDiaryWorker.MAX_RETRIES - 1,
            )

            assertEquals(ListenableWorker.Result.retry(), result)
            assertEquals(SyncStatus.PENDING.name, dao.getById(OWNER, "rec-1")?.syncStatus)
        }
    }

    @Test
    fun `syncPendingEntries marks FAILED and returns failure when runAttemptCount reaches MAX_RETRIES`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val dao = LocalFakeMealRecordDao()
            dao.insert(pendingEntity(id = "rec-1", idempotencyKey = "idem-1"))
            val remote = LocalFakeDiaryRemoteDataSource().apply {
                shouldFail = RuntimeException("Server error")
            }

            val result = SyncDiaryWorker.syncPendingEntries(
                mealRecordDao = dao,
                diaryRemoteDataSource = remote,
                dispatchers = testDispatchers(dispatcher),
                userIdProvider = { UserId(OWNER) },
                runAttemptCount = SyncDiaryWorker.MAX_RETRIES,
            )

            assertEquals(ListenableWorker.Result.failure(), result)
            assertEquals(SyncStatus.FAILED.name, dao.getById(OWNER, "rec-1")?.syncStatus)
        }
    }

    @Test
    fun `deletion stays pending after the last retry so a later run sends it`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val dao = LocalFakeMealRecordDao()
            dao.insert(
                pendingEntity(id = "del-1", idempotencyKey = "idem-del-1").copy(
                    syncStatus = SyncStatus.DELETED_PENDING.name,
                    isDeleted = true,
                ),
            )
            val remote = LocalFakeDiaryRemoteDataSource().apply { shouldFail = RuntimeException("Server error") }

            val result = SyncDiaryWorker.syncPendingEntries(
                mealRecordDao = dao,
                diaryRemoteDataSource = remote,
                dispatchers = testDispatchers(dispatcher),
                userIdProvider = { UserId(OWNER) },
                runAttemptCount = SyncDiaryWorker.MAX_RETRIES,
            )

            assertEquals(ListenableWorker.Result.failure(), result)
            assertEquals(SyncStatus.DELETED_PENDING.name, dao.getById(OWNER, "del-1")?.syncStatus)
        }
    }

    @Test
    fun `deletion made while a run is in progress is sent by the same run`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val dao = LocalFakeMealRecordDao()
            dao.insert(pendingEntity(id = "rec-1", idempotencyKey = "idem-1"))
            dao.insert(pendingEntity(id = "rec-2", idempotencyKey = "idem-2").copy(syncStatus = SyncStatus.SYNCED.name))
            val remote = LocalFakeDiaryRemoteDataSource()
            // Пока отправляется первая запись, пользователь удаляет вторую.
            remote.whileSending = { dao.markAsDeleted(OWNER, "rec-2", SyncStatus.DELETED_PENDING.name) }

            val result = SyncDiaryWorker.syncPendingEntries(
                mealRecordDao = dao,
                diaryRemoteDataSource = remote,
                dispatchers = testDispatchers(dispatcher),
                userIdProvider = { UserId(OWNER) },
                runAttemptCount = 0,
            )

            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(listOf("rec-2"), remote.deletedIds)
            assertEquals(null, dao.getById(OWNER, "rec-2"))
        }
    }

    @Test
    fun `syncPendingEntries processes DELETED_PENDING tombstones via deleteMeal and removes permanently`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val dao = LocalFakeMealRecordDao()
            dao.insert(
                pendingEntity(id = "del-1", idempotencyKey = "idem-del-1").copy(
                    syncStatus = SyncStatus.DELETED_PENDING.name,
                    isDeleted = true,
                ),
            )
            val remote = LocalFakeDiaryRemoteDataSource()

            val result = SyncDiaryWorker.syncPendingEntries(
                mealRecordDao = dao,
                diaryRemoteDataSource = remote,
                dispatchers = testDispatchers(dispatcher),
                userIdProvider = { UserId(OWNER) },
                runAttemptCount = 0,
            )

            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(listOf("del-1"), remote.deletedIds)
            assertEquals(null, dao.getById(OWNER, "del-1"))
        }
    }

    @Test
    fun `syncPendingEntries updates a record the server already has`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val dao = LocalFakeMealRecordDao()
            dao.insert(pendingEntity(id = "rec-1", idempotencyKey = "idem-1"))
            val remote = LocalFakeDiaryRemoteDataSource().apply {
                addFailure = DomainError.Conflict("Diary entry or creation key already exists")
            }

            val result = SyncDiaryWorker.syncPendingEntries(
                mealRecordDao = dao,
                diaryRemoteDataSource = remote,
                dispatchers = testDispatchers(dispatcher),
                userIdProvider = { UserId(OWNER) },
                runAttemptCount = 0,
            )

            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(listOf("rec-1"), remote.sentRecords.map { it.id.raw })
            assertEquals(listOf("idem-1", "idem-1"), remote.receivedKeys)
            assertEquals(SyncStatus.SYNCED.name, dao.getById(OWNER, "rec-1")?.syncStatus)
        }
    }

    @Test
    fun `syncPendingEntries removes a tombstone the server does not know`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val dao = LocalFakeMealRecordDao()
            dao.insert(
                pendingEntity(id = "seed-1", idempotencyKey = "idem-seed-1").copy(
                    syncStatus = SyncStatus.DELETED_PENDING.name,
                    isDeleted = true,
                ),
            )
            val remote = LocalFakeDiaryRemoteDataSource().apply {
                shouldFail = DomainError.ValidationError(field = "argument", reason = "Invalid UUID")
            }

            val result = SyncDiaryWorker.syncPendingEntries(
                mealRecordDao = dao,
                diaryRemoteDataSource = remote,
                dispatchers = testDispatchers(dispatcher),
                userIdProvider = { UserId(OWNER) },
                runAttemptCount = 0,
            )

            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(null, dao.getById(OWNER, "seed-1"))
        }
    }

    @Test
    fun `records of another account are neither sent nor changed`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val dao = LocalFakeMealRecordDao()
            dao.insert(pendingEntity(id = "theirs", idempotencyKey = "idem-theirs").copy(userId = "user-other"))
            val remote = LocalFakeDiaryRemoteDataSource()

            val result = SyncDiaryWorker.syncPendingEntries(
                mealRecordDao = dao,
                diaryRemoteDataSource = remote,
                dispatchers = testDispatchers(dispatcher),
                userIdProvider = { UserId(OWNER) },
                runAttemptCount = 0,
            )

            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(0, remote.sentRecords.size)
            assertEquals(SyncStatus.PENDING.name, dao.getById("user-other", "theirs")?.syncStatus)
        }
    }

    @Test
    fun `syncing stops as soon as the account changes`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val dao = LocalFakeMealRecordDao()
            dao.insert(pendingEntity(id = "rec-1", idempotencyKey = "idem-1"))
            dao.insert(pendingEntity(id = "rec-2", idempotencyKey = "idem-2"))
            val remote = LocalFakeDiaryRemoteDataSource()
            // Второй аккаунт входит после отправки первой записи.
            val account = UserIdProvider {
                if (remote.sentRecords.isEmpty()) UserId(OWNER) else UserId("user-other")
            }

            SyncDiaryWorker.syncPendingEntries(
                mealRecordDao = dao,
                diaryRemoteDataSource = remote,
                dispatchers = testDispatchers(dispatcher),
                userIdProvider = account,
                runAttemptCount = 0,
            )

            assertEquals(listOf("rec-1"), remote.sentRecords.map { it.id.raw })
            assertEquals(SyncStatus.PENDING.name, dao.getById(OWNER, "rec-2")?.syncStatus)
        }
    }

    private fun pendingEntity(id: String, idempotencyKey: String) = MealRecordEntity(
        id = id,
        userId = OWNER,
        idempotencyKey = idempotencyKey,
        syncStatus = SyncStatus.PENDING.name,
        mealType = "BREAKFAST",
        recordedAtEpoch = 1_700_000_000_000L,
        sourceType = "PRODUCT",
        sourceId = "prod-1",
        nameSnapshot = "Овсянка",
        weightGrams = 150.0,
        calories = 200.0,
        proteins = 7.0,
        fats = 4.0,
        carbs = 34.0,
        costAmountMinor = 4_000L,
        costCurrency = "RUB",
    )

    private class LocalFakeMealRecordDao : MealRecordDao {
        private val items = linkedMapOf<String, MealRecordEntity>()
        private val flow = MutableStateFlow<List<MealRecordEntity>>(emptyList())

        override suspend fun insert(record: MealRecordEntity) {
            items[record.id] = record
            flow.value = items.values.toList()
        }

        override suspend fun countAllIncludingDeleted(): Int = items.size

        override suspend fun getById(userId: String, id: String): MealRecordEntity? =
            items[id]?.takeIf { it.userId == userId }

        override suspend fun getPendingRecords(userId: String): List<MealRecordEntity> =
            own(userId).filter { !it.isDeleted && it.syncStatus == SyncStatus.PENDING.name }

        override suspend fun getPendingDeletedRecords(userId: String): List<MealRecordEntity> =
            own(userId).filter { it.isDeleted && it.syncStatus == SyncStatus.DELETED_PENDING.name }

        override suspend fun getFailedRecords(userId: String): List<MealRecordEntity> =
            own(userId).filter { it.syncStatus == SyncStatus.FAILED.name }

        override suspend fun requeueFailed(userId: String) = Unit

        override suspend fun requeueFailedDeletes(userId: String) = Unit

        override suspend fun updateSyncStatus(userId: String, id: String, status: String) {
            getById(userId, id)?.let { existing ->
                items[id] = existing.copy(syncStatus = status)
                flow.value = items.values.toList()
            }
        }

        override suspend fun markAsDeleted(userId: String, id: String, status: String) {
            getById(userId, id)?.let { existing ->
                items[id] = existing.copy(isDeleted = true, syncStatus = status)
                flow.value = items.values.toList()
            }
        }

        override suspend fun markSynced(userId: String, id: String) {
            if (getById(userId, id)?.isDeleted == false) updateSyncStatus(userId, id, SyncStatus.SYNCED.name)
        }

        override suspend fun getDeletedIds(userId: String): List<String> =
            own(userId).filter { it.isDeleted }.map { it.id }

        override fun getDailyRecordsFlow(userId: String, fromEpoch: Long, toEpoch: Long): Flow<List<MealRecordEntity>> =
            flow.map { list ->
                list.filter { it.userId == userId && !it.isDeleted && it.recordedAtEpoch in fromEpoch..toEpoch }
            }

        override suspend fun getDailyRecords(userId: String, fromEpoch: Long, toEpoch: Long): List<MealRecordEntity> =
            own(userId).filter { !it.isDeleted && it.recordedAtEpoch in fromEpoch..toEpoch }

        override suspend fun deletePermanently(userId: String, id: String) {
            if (getById(userId, id) != null) items.remove(id)
            flow.value = items.values.toList()
        }

        override suspend fun getUnownedRecords(): List<MealRecordEntity> = own("")

        override suspend fun claimUnowned(userId: String, ids: List<String>) = Unit

        private fun own(userId: String) = items.values.filter { it.userId == userId }
    }

    private class LocalFakeDiaryRemoteDataSource : DiaryRemoteDataSource {
        var shouldFail: Throwable? = null
        var addFailure: Throwable? = null
        val sentRecords = mutableListOf<MealRecord>()
        val receivedKeys = mutableListOf<String>()
        val deletedIds = mutableListOf<String>()
        var whileSending: suspend () -> Unit = {}

        override suspend fun addEntry(record: MealRecord): Result<MealRecord> {
            whileSending()
            receivedKeys.add(record.idempotencyKey.raw)
            (addFailure ?: shouldFail)?.let { return Result.failure(it) }
            sentRecords.add(record)
            return Result.success(record)
        }

        override suspend fun updateEntry(record: MealRecord): Result<MealRecord> {
            receivedKeys.add(record.idempotencyKey.raw)
            shouldFail?.let { return Result.failure(it) }
            sentRecords.removeAll { it.id == record.id }
            sentRecords.add(record)
            return Result.success(record)
        }

        override suspend fun getDailyEntries(
            date: String,
            timeZone: String,
            targetUserId: UserId?,
        ): Result<List<MealRecord>> = Result.success(sentRecords.toList())

        override suspend fun getRange(
            fromIso: String,
            untilIso: String,
            timeZone: String,
            targetUserId: UserId?,
        ): Result<List<MealRecord>> = Result.success(sentRecords.toList())

        override suspend fun deleteMeal(entryId: String): Result<Unit> {
            shouldFail?.let { return Result.failure(it) }
            deletedIds.add(entryId)
            return Result.success(Unit)
        }
    }
}
