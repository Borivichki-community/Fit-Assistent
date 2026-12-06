package dev.andre.nutritionist.data.repository

import app.cash.turbine.test
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.FakeDiaryRemoteDataSource
import dev.andre.nutritionist.fake.FakeMealRecordDao
import dev.andre.nutritionist.fake.FakeSyncScheduler
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val OWNER = "user-owner"

class DiaryTombstoneSyncTest {

    private lateinit var dao: FakeMealRecordDao
    private lateinit var remoteDataSource: FakeDiaryRemoteDataSource
    // Планировщик общий у диспетчера и runTest: ожидание ответа сервера ограничено временем теста.
    private val scheduler = TestCoroutineScheduler()
    private lateinit var syncScheduler: FakeSyncScheduler
    private lateinit var dispatchers: TestCoroutineDispatchers
    private lateinit var repository: DiaryRepositoryImpl

    @BeforeTest
    fun setUp() {
        dao = FakeMealRecordDao()
        remoteDataSource = FakeDiaryRemoteDataSource()
        syncScheduler = FakeSyncScheduler()
        dispatchers = TestCoroutineDispatchers(UnconfinedTestDispatcher(scheduler))
        repository = DiaryRepositoryImpl(
            dao = dao,
            remoteDataSource = remoteDataSource,
            dispatchers = dispatchers,
            userIdProvider = { UserId(OWNER) },
            syncScheduler = syncScheduler,
        )
    }

    @Test
    fun `deleteEntry hides record at once without waiting for the server and sync removes it`() = runTest(scheduler) {
        val fromEpoch = 1700000000000L
        val toEpoch = 1700086400000L
        val record = createRecord(id = "rec-del-online", timestampMs = 1700005000000L)
        repository.addEntry(record)

        repository.observeDailyRecords(fromEpoch, toEpoch).test {
            assertEquals(listOf("rec-del-online"), awaitItem().map { it.id.raw })

            val deleteResult = repository.deleteEntry(record.id)
            assertTrue(deleteResult.isSuccess)

            assertTrue(awaitItem().isEmpty())
            assertTrue(remoteDataSource.deletedEntryIds.isEmpty())
            assertEquals(1, syncScheduler.scheduleCallCount)

            repository.syncPendingRecords()

            assertNull(dao.getById(OWNER, "rec-del-online"))
            assertEquals(listOf("rec-del-online"), remoteDataSource.deletedEntryIds)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `record deleted while it is being sent stays queued for deletion`() = runTest(scheduler) {
        val record = createRecord(id = "rec-race")
        repository.addEntry(record)
        repository.deleteEntry(record.id)

        // Ответ на отправку приходит уже после удаления.
        dao.markSynced(OWNER, record.id.raw)

        assertEquals(listOf("rec-race"), dao.getPendingDeletedRecords(OWNER).map { it.id })
    }

    @Test
    fun `deleteEntry offline creates DELETED_PENDING tombstone excludes from UI queries and schedules sync`() = runTest(scheduler) {
        val fromEpoch = 1700000000000L
        val toEpoch = 1700086400000L
        val record = createRecord(id = "rec-del-offline", timestampMs = 1700005000000L)
        repository.addEntry(record)

        remoteDataSource.shouldFailDelete = DomainError.NetworkUnavailable("Offline")

        repository.observeDailyRecords(fromEpoch, toEpoch).test {
            assertEquals(1, awaitItem().size)

            val deleteResult = repository.deleteEntry(record.id)
            assertTrue(deleteResult.isSuccess)

            // Reactive Flow immediately hides the tombstoned record
            assertTrue(awaitItem().isEmpty())

            // Tombstone remains stored in Room with isDeleted = true and DELETED_PENDING status
            val stored = dao.getById(OWNER, "rec-del-offline")
            assertNotNull(stored)
            assertTrue(stored.isDeleted)
            assertEquals(SyncStatus.DELETED_PENDING.name, stored.syncStatus)

            // Excluded from daily records & pending additions, included in pending deletions
            assertTrue(repository.getDailyRecords(fromEpoch, toEpoch).getOrThrow().isEmpty())
            assertTrue(repository.getPendingRecords().isEmpty())
            assertEquals(listOf("rec-del-offline"), dao.getPendingDeletedRecords(OWNER).map { it.id })
            assertEquals(1, syncScheduler.scheduleCallCount)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `syncPendingRecords syncs both PENDING additions and DELETED_PENDING tombstones`() = runTest(scheduler) {
        // 1. Add rec-1 while online so it exists on remote, then delete it while offline
        val toDelete = createRecord(id = "rec-to-delete", timestampMs = 1700005000000L)
        repository.addEntry(toDelete)

        remoteDataSource.shouldFailDelete = DomainError.NetworkUnavailable("Offline")
        repository.deleteEntry(toDelete.id)

        // 2. Add rec-2 while offline -> stays PENDING
        remoteDataSource.shouldFail = DomainError.NetworkUnavailable("Offline")
        val toAdd = createRecord(id = "rec-to-add", timestampMs = 1700006000000L)
        repository.addEntry(toAdd)

        assertEquals(1, dao.getPendingRecords(OWNER).size)
        assertEquals(1, dao.getPendingDeletedRecords(OWNER).size)

        // 3. Network returns
        remoteDataSource.shouldFail = null
        remoteDataSource.shouldFailDelete = null
        val syncResult = repository.syncPendingRecords()

        assertTrue(syncResult.isSuccess)
        assertEquals(2, syncResult.getOrThrow())

        // Addition is SYNCED, tombstone is permanently removed
        assertEquals(SyncStatus.SYNCED.name, dao.getById(OWNER, "rec-to-add")?.syncStatus)
        assertNull(dao.getById(OWNER, "rec-to-delete"))
        assertTrue(dao.getPendingRecords(OWNER).isEmpty())
        assertTrue(dao.getPendingDeletedRecords(OWNER).isEmpty())
        assertEquals(listOf("rec-to-delete"), remoteDataSource.deletedEntryIds)
        assertEquals(listOf("rec-to-add"), remoteDataSource.sentRecords.map { it.id.raw })
    }

    @Test
    fun `syncPendingRecords drops a tombstone the server does not have or cannot accept`() = runTest(scheduler) {
        listOf(
            DomainError.NotFound(entity = "Resource", id = "gone"),
            DomainError.ValidationError(field = "argument", reason = "Invalid UUID"),
        ).forEachIndexed { index, refusal ->
            val record = createRecord(id = "rec-absent-$index")
            repository.addEntry(record)
            remoteDataSource.shouldFailDelete = DomainError.NetworkUnavailable("Offline")
            repository.deleteEntry(record.id)
            remoteDataSource.shouldFailDelete = refusal

            val syncResult = repository.syncPendingRecords()

            assertEquals(1, syncResult.getOrThrow())
            assertNull(dao.getById(OWNER, record.id.raw))
            remoteDataSource.shouldFailDelete = null
        }
    }

    @Test
    fun `syncPendingRecords keeps a tombstone while the server only refuses access`() = runTest(scheduler) {
        val record = createRecord(id = "rec-forbidden")
        repository.addEntry(record)
        remoteDataSource.shouldFailDelete = DomainError.Forbidden("No access")
        repository.deleteEntry(record.id)

        val syncResult = repository.syncPendingRecords()

        assertEquals(0, syncResult.getOrThrow())
        assertEquals(listOf("rec-forbidden"), dao.getPendingDeletedRecords(OWNER).map { it.id })
    }

    @Test
    fun `getRange hides DELETED_PENDING tombstones returned by remote and merges local PENDING entries`() = runTest(scheduler) {
        // Record on 2023-11-15 (epoch 1700006400_000 is 2023-11-15T00:00:00Z, 1700010000_000 is 01:00:00Z)
        val syncedRecord = createRecord(id = "rec-synced", timestampMs = 1700010000000L)
        val tombstonedRecord = createRecord(id = "rec-tombstone", timestampMs = 1700015000000L)
        repository.addEntry(syncedRecord)
        repository.addEntry(tombstonedRecord)

        // Tombstone rec-tombstone offline while remote still returns it
        remoteDataSource.shouldFailDelete = DomainError.NetworkUnavailable("Timeout")
        repository.deleteEntry(tombstonedRecord.id)

        // Add rec-pending offline
        remoteDataSource.shouldFail = DomainError.NetworkUnavailable("Timeout")
        val pendingRecord = createRecord(id = "rec-pending", timestampMs = 1700020000000L)
        repository.addEntry(pendingRecord)

        // Network recovers for getRange
        remoteDataSource.shouldFail = null
        val rangeResult = repository.getRange(
            fromIso = "2023-11-14",
            untilIso = "2023-11-16",
            targetUserId = null,
            timeZone = "UTC",
        )

        assertTrue(rangeResult.isSuccess)
        val ids = rangeResult.getOrThrow().map { it.id.raw }
        assertEquals(listOf("rec-synced", "rec-pending"), ids)
    }

    @Test
    fun `records received from the server stay available without a connection`() = runTest(scheduler) {
        val fromServer = createRecord(id = "rec-other-device", timestampMs = 1700010000000L)
        val editedHere = createRecord(id = "rec-edited", timestampMs = 1700012000000L)
        remoteDataSource.shouldFail = DomainError.NetworkUnavailable("Offline")
        repository.addEntry(editedHere.copy(weightGrams = 300.0))
        remoteDataSource.shouldFail = null
        // Сервер знает старую версию изменённой записи и запись с другого устройства.
        remoteDataSource.sentRecords.addAll(listOf(fromServer, editedHere))

        repository.getRange("2023-11-14", "2023-11-16", targetUserId = null, timeZone = "UTC")
        remoteDataSource.shouldFail = DomainError.NetworkUnavailable("Offline")
        val offline = repository.getRange("2023-11-14", "2023-11-16", targetUserId = null, timeZone = "UTC")

        val records = offline.getOrThrow()
        assertEquals(listOf("rec-other-device", "rec-edited"), records.map { it.id.raw })
        assertEquals(300.0, records.last().weightGrams)
        assertEquals(listOf("rec-edited"), repository.getPendingRecords().map { it.id.raw })
    }

    @Test
    fun `getRange with targetUserId queries remote for coach student and does not fall back to own Room`() = runTest(scheduler) {
        val ownRecord = createRecord(id = "rec-own", timestampMs = 1700010000000L)
        repository.addEntry(ownRecord)

        val studentId = UserId("student-42")
        val studentRecord = createRecord(id = "rec-student", timestampMs = 1700012000000L)
        remoteDataSource.recordsByTargetUser[studentId.raw] = listOf(studentRecord)

        val result = repository.getRange(
            fromIso = "2023-11-14",
            untilIso = "2023-11-16",
            targetUserId = studentId,
            timeZone = "UTC",
        )

        assertTrue(result.isSuccess)
        assertEquals(listOf(studentRecord), result.getOrThrow())
        assertEquals(studentId, remoteDataSource.lastGetRangeTargetUserId)

        // When student remote request fails, must NOT leak local coach Room data
        remoteDataSource.shouldFail = DomainError.Forbidden("No coach access")
        val errorResult = repository.getRange(
            fromIso = "2023-11-14",
            untilIso = "2023-11-16",
            targetUserId = studentId,
            timeZone = "UTC",
        )
        assertTrue(errorResult.isFailure)
        assertTrue(errorResult.exceptionOrNull() is DomainError.Forbidden)
    }

    @Test
    fun `record the server neither accepts nor finds is reissued under a new id and key and synced`() = runTest(scheduler) {
        val record = createRecord(id = "rec-orphan")
        remoteDataSource.orphanIds.add("rec-orphan")
        repository.addEntry(record)

        val result = repository.syncPendingRecords()

        assertEquals(1, result.getOrNull())
        assertNull(dao.getById(OWNER, "rec-orphan"))
        val sent = remoteDataSource.sentRecords.single()
        assertTrue(sent.id.raw != "rec-orphan")
        assertTrue(sent.idempotencyKey != record.idempotencyKey)
        assertEquals(record.nameSnapshot, sent.nameSnapshot)
        assertEquals(SyncStatus.SYNCED.name, dao.getById(OWNER, sent.id.raw)?.syncStatus)
        assertTrue(dao.getPendingRecords(OWNER).isEmpty())
    }

    private fun createRecord(
        id: String,
        key: IdempotencyKey = IdempotencyKey.generate(),
        timestampMs: Long = 1700000000000L,
    ) = MealRecord(
        id = MealRecordId(id),
        mealType = MealType.LUNCH,
        recordedAt = Instant.fromEpochMilliseconds(timestampMs),
        sourceType = EntrySourceType.PRODUCT,
        nameSnapshot = "Куриная грудка",
        weightGrams = 180.0,
        nutrition = NutritionFacts(calories = 220.0, proteins = 40.0, fats = 4.0, carbs = 2.0),
        cost = Money.fromRubles(95.0),
        idempotencyKey = key,
        syncStatus = SyncStatus.PENDING,
    )
}
