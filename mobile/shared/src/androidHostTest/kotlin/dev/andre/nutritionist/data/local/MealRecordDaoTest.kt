package dev.andre.nutritionist.data.local

import androidx.room.Room
import app.cash.turbine.test
import dev.andre.nutritionist.data.local.dao.MealRecordDao
import dev.andre.nutritionist.data.local.entity.MealRecordEntity
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val OWNER = "user-owner"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MealRecordDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: MealRecordDao

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        database = Room.inMemoryDatabaseBuilder<AppDatabase>(context)
            .allowMainThreadQueries()
            .build()
        dao = database.mealRecordDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertAndGetById_success() = runTest {
        val entity = createEntity(id = "rec-1", name = "Куриное филе")
        dao.insert(entity)

        val loaded = dao.getById(OWNER, "rec-1")
        assertNotNull(loaded)
        assertEquals("rec-1", loaded?.id)
        assertEquals("Куриное филе", loaded?.nameSnapshot)
        assertEquals("PENDING", loaded?.syncStatus)
        assertEquals("idem-key-1", loaded?.idempotencyKey)
    }

    @Test
    fun getPendingRecords_returnsOnlyPending() = runTest {
        val pending1 = createEntity(id = "p-1", syncStatus = "PENDING")
        val synced = createEntity(id = "s-1", syncStatus = "SYNCED")
        val pending2 = createEntity(id = "p-2", syncStatus = "PENDING")

        dao.insert(pending1)
        dao.insert(synced)
        dao.insert(pending2)

        val pendingList = dao.getPendingRecords(OWNER)
        assertEquals(2, pendingList.size)
        assertTrue(pendingList.any { it.id == "p-1" })
        assertTrue(pendingList.any { it.id == "p-2" })
    }

    @Test
    fun updateSyncStatus_updatesStatusCorrectly() = runTest {
        val entity = createEntity(id = "rec-sync", syncStatus = "PENDING")
        dao.insert(entity)

        dao.updateSyncStatus(OWNER, "rec-sync", "SYNCED")

        val updated = dao.getById(OWNER, "rec-sync")
        assertNotNull(updated)
        assertEquals("SYNCED", updated?.syncStatus)
    }

    @Test
    fun getDailyRecordsFlow_filtersDateRangeAndEmitsTurbine() = runTest {
        val dayStart = 1700000000000L
        val dayEnd = 1700086400000L

        val inRange1 = createEntity(id = "r-1", timestampEpoch = 1700010000000L)
        val inRange2 = createEntity(id = "r-2", timestampEpoch = 1700050000000L)
        val outOfRange = createEntity(id = "r-out", timestampEpoch = 1700100000000L)

        dao.getDailyRecordsFlow(OWNER, dayStart, dayEnd).test {
            val initial = awaitItem()
            assertTrue(initial.isEmpty())

            dao.insert(inRange1)
            val first = awaitItem()
            assertEquals(1, first.size)
            assertEquals("r-1", first.first().id)

            dao.insert(inRange2)
            val second = awaitItem()
            assertEquals(2, second.size)

            dao.insert(outOfRange) // Out of range, should not change filtered list
            // No emission expected for out-of-range record query, or same items
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun deleteById_removesRecord() = runTest {
        val entity = createEntity(id = "to-del")
        dao.insert(entity)
        assertNotNull(dao.getById(OWNER, "to-del"))

        dao.deletePermanently(OWNER, "to-del")
        assertNull(dao.getById(OWNER, "to-del"))
    }

    @Test
    fun markAsDeleted_excludesFromFlowAndAppearsInPendingDeletedRecords() = runTest {
        val dayStart = 1700000000000L
        val dayEnd = 1700086400000L
        val entity = createEntity(id = "tomb-1", syncStatus = "SYNCED", timestampEpoch = 1700010000000L)
        dao.insert(entity)

        dao.getDailyRecordsFlow(OWNER, dayStart, dayEnd).test {
            assertEquals(1, awaitItem().size)

            dao.markAsDeleted(OWNER, "tomb-1")
            assertEquals(0, awaitItem().size)

            val pendingDeleted = dao.getPendingDeletedRecords(OWNER)
            assertEquals(1, pendingDeleted.size)
            assertEquals("tomb-1", pendingDeleted.first().id)
            assertEquals("DELETED_PENDING", pendingDeleted.first().syncStatus)
            assertTrue(pendingDeleted.first().isDeleted)

            dao.deletePermanently(OWNER, "tomb-1")
            assertNull(dao.getById(OWNER, "tomb-1"))
            assertTrue(dao.getPendingDeletedRecords(OWNER).isEmpty())

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun roomDiaryInitialSeeder_seedsEpicaYogurtOnceAndDoesNotResurrectAfterTombstone() = runTest {
        val dispatchers = object : CoroutineDispatchers {
            override val main: CoroutineDispatcher = Dispatchers.Unconfined
            override val io: CoroutineDispatcher = Dispatchers.Unconfined
            override val default: CoroutineDispatcher = Dispatchers.Unconfined
            override val unconfined: CoroutineDispatcher = Dispatchers.Unconfined
        }
        val fixedNowMs = 1_795_636_290_000L
        val seeder = RoomDiaryInitialSeeder(
            mealRecordDao = dao,
            dispatchers = dispatchers,
            userIdProvider = { UserId(OWNER) },
            nowProvider = { fixedNowMs },
        )

        seeder.ensureSeeded()
        seeder.ensureSeeded() // Повторный вызов идемпотентен

        assertEquals(1, dao.countAllIncludingDeleted())
        val seeded = dao.getById(OWNER, RoomDiaryInitialSeeder.EPICA_RECORD_ID)
        assertNotNull(seeded)
        assertEquals("Йогурт Epica", seeded?.nameSnapshot)
        assertEquals("LUNCH", seeded?.mealType)
        assertEquals("20000000-0000-0000-0000-000000000112", seeded?.sourceId)
        assertEquals(85.0, seeded?.calories ?: 0.0, 0.001)
        assertEquals(9500L, seeded?.costAmountMinor)

        // После удаления пользователем повторная инициализация не восстанавливает запись
        dao.markAsDeleted(OWNER, RoomDiaryInitialSeeder.EPICA_RECORD_ID)
        seeder.ensureSeeded()

        assertEquals(1, dao.countAllIncludingDeleted())
        val activeToday = dao.getDailyRecords(OWNER, fixedNowMs - 10_000L, fixedNowMs + 10_000L)
        assertTrue(activeToday.isEmpty())

        // Даже после физического удаления записи в БД в рамках сессии повторный вызов не воскрешает её
        dao.deletePermanently(OWNER, RoomDiaryInitialSeeder.EPICA_RECORD_ID)
        seeder.ensureSeeded()
        assertEquals(0, dao.countAllIncludingDeleted())
    }

    @Test
    fun anotherUsersRecordsAreInvisibleAndUntouchable() = runTest {
        dao.insert(createEntity(id = "mine"))
        dao.insert(createEntity(id = "theirs", owner = "user-other"))

        assertEquals(listOf("mine"), dao.getPendingRecords(OWNER).map { it.id })
        assertEquals(listOf("mine"), dao.getDailyRecords(OWNER, 0L, Long.MAX_VALUE).map { it.id })
        assertNull(dao.getById(OWNER, "theirs"))

        dao.updateSyncStatus(OWNER, "theirs", "SYNCED")
        dao.markAsDeleted(OWNER, "theirs")
        dao.deletePermanently(OWNER, "theirs")

        val theirs = dao.getById("user-other", "theirs")
        assertEquals("PENDING", theirs?.syncStatus)
        assertEquals(false, theirs?.isDeleted)
    }

    @Test
    fun unownedRecordsAreClaimedOnlyById() = runTest {
        dao.insert(createEntity(id = "confirmed", owner = ""))
        dao.insert(createEntity(id = "unknown", owner = ""))
        dao.insert(createEntity(id = "theirs", owner = "user-other"))

        assertTrue(dao.getDailyRecords(OWNER, 0L, Long.MAX_VALUE).isEmpty())
        dao.claimUnowned(OWNER, listOf("confirmed", "theirs"))

        assertEquals(listOf("confirmed"), dao.getDailyRecords(OWNER, 0L, Long.MAX_VALUE).map { it.id })
        assertEquals(listOf("unknown"), dao.getUnownedRecords().map { it.id })
        assertNotNull(dao.getById("user-other", "theirs"))
    }

    private fun createEntity(
        id: String,
        name: String = "Test Meal",
        syncStatus: String = "PENDING",
        timestampEpoch: Long = 1700000000000L,
        owner: String = OWNER,
    ) = MealRecordEntity(
        id = id,
        userId = owner,
        idempotencyKey = "idem-key-1",
        syncStatus = syncStatus,
        mealType = "BREAKFAST",
        recordedAtEpoch = timestampEpoch,
        sourceType = "PRODUCT",
        sourceId = "prod-1",
        nameSnapshot = name,
        weightGrams = 200.0,
        calories = 250.0,
        proteins = 20.0,
        fats = 5.0,
        carbs = 30.0,
        costAmountMinor = 5000L,
        costCurrency = "RUB",
    )
}
