package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.domain.coaching.DiaryWriteTarget
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.ClientDiaryRepository
import dev.andre.nutritionist.fake.FakeDiaryRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class TargetAwareDiaryRepositoryTest {

    private val record = MealRecord(
        id = MealRecordId("r"),
        mealType = MealType.LUNCH,
        recordedAt = Instant.fromEpochMilliseconds(0),
        sourceType = EntrySourceType.RECIPE,
        sourceId = "recipe-1",
        nameSnapshot = "Суп",
        weightGrams = 300.0,
        nutrition = NutritionFacts(200.0, 10.0, 5.0, 20.0),
        idempotencyKey = IdempotencyKey("k"),
        syncStatus = SyncStatus.PENDING,
    )

    private class Clients : ClientDiaryRepository {
        val saved = mutableListOf<Pair<UserId, MealRecord>>()
        val updated = mutableListOf<MealRecord>()
        val deleted = mutableListOf<MealRecordId>()
        override suspend fun save(client: UserId, record: MealRecord, isNew: Boolean): Result<Unit> {
            if (isNew) saved += client to record else updated += record
            return Result.success(Unit)
        }
        override suspend fun delete(client: UserId, id: MealRecordId): Result<Unit> {
            deleted += id
            return Result.success(Unit)
        }
    }

    @Test
    fun `while a coach adds for a client the new record goes to the client diary and then back to own`() = runTest {
        val own = FakeDiaryRepository()
        val clients = Clients()
        val target = DiaryWriteTarget()
        val repository = TargetAwareDiaryRepository(own, target, clients)

        target.writeForClient(DiaryWriteTarget.Client(UserId("client")))
        repository.addEntry(record)
        assertEquals(listOf(UserId("client") to record), clients.saved)
        assertEquals(0, own.addEntryCallCount)

        target.writeOwn()
        repository.addEntry(record)
        assertEquals(1, own.addEntryCallCount)
        assertEquals(1, clients.saved.size)
    }

    @Test
    fun `a client record opened by the coach is read, changed and deleted in the client diary`() = runTest {
        val own = FakeDiaryRepository()
        val clients = Clients()
        val target = DiaryWriteTarget()
        val repository = TargetAwareDiaryRepository(own, target, clients)
        target.writeForClient(DiaryWriteTarget.Client(UserId("client"), editing = record))

        assertEquals(record, repository.getEntryById(record.id))
        val bigger = record.copy(weightGrams = 450.0)
        repository.updateEntry(bigger)
        repository.deleteEntry(record.id)

        assertEquals(listOf(bigger), clients.updated)
        assertEquals(listOf(record.id), clients.deleted)
        assertEquals(bigger, target.current.value?.editing)
        assertEquals(null, own.getEntryById(record.id))
    }
}
