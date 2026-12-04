package dev.andre.nutritionist.data.repository

import app.cash.turbine.test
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

class DiaryRepositoryImplTest {

    // Планировщик общий у диспетчера и runTest: ожидание ответа сервера ограничено временем теста.
    private val scheduler = TestCoroutineScheduler()
    private lateinit var dao: FakeMealRecordDao
    private lateinit var remoteDataSource: FakeDiaryRemoteDataSource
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
    fun `addEntry happy path saves to Room as PENDING then updates to SYNCED on remote success`() = runTest(scheduler) {
        val key = IdempotencyKey.generate()
        val record = createRecord(id = "rec-1", key = key)

        val result = repository.addEntry(record)

        assertTrue(result.isSuccess)
        val returned = result.getOrThrow()
        assertEquals(SyncStatus.SYNCED, returned.syncStatus)

        // Verify Room has SYNCED and SyncScheduler was not triggered
        val inRoom = dao.getById(OWNER, "rec-1")
        assertNotNull(inRoom)
        assertEquals("SYNCED", inRoom.syncStatus)
        assertEquals(key.raw, inRoom.idempotencyKey)
        assertEquals(0, syncScheduler.scheduleCallCount)

        // Verify remote was called once with that idempotency key
        assertEquals(1, remoteDataSource.addEntryCallCount)
        assertEquals(listOf(key.raw), remoteDataSource.receivedIdempotencyKeys)
    }

    @Test
    fun `addEntry offline-first saves PENDING preserves idempotencyKey and schedules background sync`() = runTest(scheduler) {
        remoteDataSource.shouldFail = RuntimeException("Network timeout")
        val key = IdempotencyKey.generate()
        val record = createRecord(id = "rec-offline", key = key)

        val result = repository.addEntry(record)

        // Even though remote failed, local save succeeded (offline-first)
        assertTrue(result.isSuccess)
        val returned = result.getOrThrow()
        assertEquals(SyncStatus.PENDING, returned.syncStatus)
        assertEquals(1, syncScheduler.scheduleCallCount)

        // Room keeps PENDING with unchanged idempotencyKey
        val inRoom = dao.getById(OWNER, "rec-offline")
        assertNotNull(inRoom)
        assertEquals("PENDING", inRoom.syncStatus)
        assertEquals(key.raw, inRoom.idempotencyKey)
    }

    @Test
    fun `addEntry does not wait for a silent server and leaves the record PENDING for later sync`() = runTest(scheduler) {
        remoteDataSource.isSilent = true
        val key = IdempotencyKey.generate()

        val result = repository.addEntry(createRecord(id = "rec-slow", key = key))

        assertTrue(result.isSuccess)
        assertEquals(SyncStatus.PENDING, result.getOrThrow().syncStatus)
        assertEquals(1, syncScheduler.scheduleCallCount)
        val inRoom = assertNotNull(dao.getById(OWNER, "rec-slow"))
        assertEquals("PENDING", inRoom.syncStatus)
        assertEquals(key.raw, inRoom.idempotencyKey)
    }

    @Test
    fun `syncPendingRecords resends PENDING records with SAME idempotencyKey and marks SYNCED`() = runTest(scheduler) {
        // Prepare offline record in Room
        val key = IdempotencyKey.generate()
        remoteDataSource.shouldFail = RuntimeException("Network offline")
        repository.addEntry(createRecord(id = "rec-pending", key = key))

        assertEquals(1, dao.getPendingRecords(OWNER).size)

        // Network is restored!
        remoteDataSource.shouldFail = null
        val syncResult = repository.syncPendingRecords()

        assertTrue(syncResult.isSuccess)
        assertEquals(1, syncResult.getOrThrow())

        // Verify record in Room is now SYNCED
        val inRoom = dao.getById(OWNER, "rec-pending")
        assertNotNull(inRoom)
        assertEquals("SYNCED", inRoom.syncStatus)

        // Verify the SAME idempotency key was used on retry
        assertEquals(2, remoteDataSource.receivedIdempotencyKeys.size)
        assertEquals(key.raw, remoteDataSource.receivedIdempotencyKeys[0])
        assertEquals(key.raw, remoteDataSource.receivedIdempotencyKeys[1])
    }

    @Test
    fun `a sent record that the server no longer returns leaves the device and an unsent one stays`() =
        runTest(scheduler) {
            val at = Instant.parse("2026-12-04T10:00:00Z").toEpochMilliseconds()
            repository.addEntry(createRecord(id = "rec-removed-by-coach", timestampMs = at))
            remoteDataSource.shouldFail = RuntimeException("Offline")
            repository.addEntry(createRecord(id = "rec-waiting", timestampMs = at))
            remoteDataSource.shouldFail = null
            remoteDataSource.sentRecords.clear()

            val shown = repository.getRange("2026-12-04", "2026-12-04", targetUserId = null, timeZone = "UTC")

            assertEquals(listOf("rec-waiting"), shown.getOrThrow().map { it.id.raw })
            assertNull(dao.getById(OWNER, "rec-removed-by-coach"))
        }

    @Test
    fun `observeDailyRecords emits Room changes reactively`() = runTest(scheduler) {
        val fromEpoch = 1700000000000L
        val toEpoch = 1700086400000L

        repository.observeDailyRecords(fromEpoch, toEpoch).test {
            // Initial empty
            val initial = awaitItem()
            assertTrue(initial.isEmpty())

            // Add an entry within date range
            val record = createRecord(id = "rec-in-range", timestampMs = 1700005000000L)
            repository.addEntry(record)

            val updated = awaitItem()
            assertEquals(1, updated.size)
            assertEquals("rec-in-range", updated.first().id.raw)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `another account neither sees nor sends the records left on the device`() = runTest(scheduler) {
        var account: UserId? = UserId(OWNER)
        val shared = DiaryRepositoryImpl(dao, remoteDataSource, dispatchers, { account }, syncScheduler)
        remoteDataSource.shouldFail = RuntimeException("Offline")
        shared.addEntry(createRecord(id = "rec-client", key = IdempotencyKey.generate()))
        remoteDataSource.shouldFail = null
        val sentBefore = remoteDataSource.addEntryCallCount

        account = UserId("user-coach")
        assertTrue(shared.getDailyRecords(0L, Long.MAX_VALUE).getOrThrow().isEmpty())
        assertTrue(shared.getPendingRecords().isEmpty())
        shared.observeDailyRecords(0L, Long.MAX_VALUE).test {
            assertTrue(awaitItem().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(0, shared.syncPendingRecords().getOrThrow())
        assertEquals(sentBefore, remoteDataSource.addEntryCallCount)

        account = null
        assertTrue(shared.addEntry(createRecord(id = "rec-nobody", key = IdempotencyKey.generate())).isFailure)

        account = UserId(OWNER)
        assertEquals(1, shared.syncPendingRecords().getOrThrow())
    }

    @Test
    fun `reopening the diary claims the records the server confirms and requeues pending ones`() = runTest(scheduler) {
        remoteDataSource.shouldFail = RuntimeException("Offline")
        repository.addEntry(createRecord(id = "rec-waiting", key = IdempotencyKey.generate()))
        remoteDataSource.shouldFail = null
        val legacy = requireNotNull(dao.getById(OWNER, "rec-waiting"))
        dao.insert(legacy.copy(id = "rec-legacy", userId = "", syncStatus = "SYNCED"))
        dao.insert(legacy.copy(id = "rec-foreign", userId = "", syncStatus = "SYNCED"))
        remoteDataSource.sentRecords.add(createRecord(id = "rec-legacy", key = IdempotencyKey.generate()))
        val scheduledBefore = syncScheduler.scheduleCallCount

        repository.resumeOwnRecords()

        assertNotNull(dao.getById(OWNER, "rec-legacy"))
        assertEquals(listOf("rec-foreign"), dao.getUnownedRecords().map { it.id })
        assertEquals(scheduledBefore + 1, syncScheduler.scheduleCallCount)
    }

    private fun createRecord(
        id: String,
        key: IdempotencyKey = IdempotencyKey.generate(),
        timestampMs: Long = 1700000000000L,
    ) = MealRecord(
        id = MealRecordId(id),
        mealType = MealType.BREAKFAST,
        recordedAt = Instant.fromEpochMilliseconds(timestampMs),
        sourceType = EntrySourceType.PRODUCT,
        nameSnapshot = "Овсянка",
        weightGrams = 200.0,
        nutrition = NutritionFacts(calories = 200.0, proteins = 8.0, fats = 4.0, carbs = 34.0),
        cost = Money.fromRubles(40.0),
        idempotencyKey = key,
        syncStatus = SyncStatus.PENDING,
    )
}
