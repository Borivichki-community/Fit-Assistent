package dev.andre.nutritionist.data.repository

import com.budgetntr.proto.recipe.v1.ListProgressRequest
import com.budgetntr.proto.recipe.v1.ListProgressResponse
import com.budgetntr.proto.recipe.v1.ProgressEntryProto
import com.budgetntr.proto.recipe.v1.SaveProgressEntryRequest
import dev.andre.nutritionist.data.local.dao.ProgressDao
import dev.andre.nutritionist.data.local.entity.ProgressEntryEntity
import dev.andre.nutritionist.data.remote.grpc.ProgressGrpcServiceClient
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ProgressEntry
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class ProgressRepositoryImplTest {

    private val me = UserId("me")
    private val monday = LocalDate(2026, 11, 23)
    private val tuesday = LocalDate(2026, 11, 24)
    private val dao = FakeProgressDao()
    private val client = FakeProgressClient()

    private fun repository() = ProgressRepositoryImpl(dao, client, TestCoroutineDispatchers())

    @Test
    fun savedWithoutNetworkIsShownAtOnceAndSentLater() = runTest {
        val repository = repository()
        client.failure = DomainError.NetworkUnavailable("offline")

        assertTrue(repository.save(me, ProgressEntry(monday, weightKg = 80.5)).isSuccess)
        assertTrue(repository.syncPending(me).isFailure)

        assertEquals(listOf(ProgressEntry(monday, weightKg = 80.5)), repository.observe(me).first())
        assertEquals("PENDING", dao.row(me, monday)?.syncStatus)

        client.failure = null
        assertTrue(repository.syncPending(me).isSuccess)

        assertEquals(listOf(ProgressEntryProto(monday.toString(), weightKg = 80.5)), client.saved)
        assertEquals("SYNCED", dao.row(me, monday)?.syncStatus)
    }

    @Test
    fun removedDayIsHiddenAndDisappearsAfterSending() = runTest {
        val repository = repository()
        repository.save(me, ProgressEntry(monday, waistCm = 90.0))
        repository.syncPending(me)

        repository.save(me, ProgressEntry(monday))

        assertTrue(repository.observe(me).first().isEmpty())
        repository.syncPending(me)
        assertEquals(null, dao.row(me, monday))
        assertEquals(ProgressEntryProto(monday.toString()), client.saved.last())
    }

    @Test
    fun dayChangedWhileBeingSentStaysInTheQueue() = runTest {
        val repository = repository()
        repository.save(me, ProgressEntry(monday, weightKg = 80.0))
        client.onSave = { repository.save(me, ProgressEntry(monday, weightKg = 79.0)) }

        repository.syncPending(me)

        assertEquals("PENDING", dao.row(me, monday)?.syncStatus)
        assertEquals(79.0, dao.row(me, monday)?.weightKg)
    }

    @Test
    fun refreshTakesServerDaysButKeepsUnsentChanges() = runTest {
        val repository = repository()
        repository.save(me, ProgressEntry(monday, weightKg = 80.0))
        repository.save(me, ProgressEntry(tuesday, weightKg = 79.0))
        repository.syncPending(me)
        repository.save(me, ProgressEntry(tuesday, weightKg = 78.5))
        // Понедельник удалён на другом устройстве, вторник на сервере ещё старый.
        client.stored = listOf(ProgressEntryProto(tuesday.toString(), weightKg = 79.0))

        assertTrue(repository.refresh(me, monday, tuesday).isSuccess)

        assertEquals(listOf(ProgressEntry(tuesday, weightKg = 78.5)), repository.observe(me).first())
        assertEquals(ListProgressRequest("me", monday.toString(), tuesday.toString()), client.requested)
    }

    @Test
    fun closedDiaryRemovesCachedClientDaysAndNoNetworkKeepsThem() = runTest {
        val repository = repository()
        val student = UserId("student")
        client.stored = listOf(ProgressEntryProto(monday.toString(), weightKg = 60.0))
        repository.refresh(student, monday, tuesday)

        client.failure = DomainError.NetworkUnavailable("offline")
        assertTrue(repository.refresh(student, monday, tuesday).isFailure)
        assertEquals(1, repository.observe(student).first().size)

        client.failure = DomainError.Forbidden("closed")
        assertTrue(repository.refresh(student, monday, tuesday).isFailure)
        assertTrue(repository.observe(student).first().isEmpty())
    }
}

private class FakeProgressDao : ProgressDao {
    private val rows = MutableStateFlow(emptyMap<Pair<String, String>, ProgressEntryEntity>())

    fun row(userId: UserId, day: LocalDate): ProgressEntryEntity? = rows.value[userId.raw to day.toString()]

    override fun observe(userId: String): Flow<List<ProgressEntryEntity>> =
        rows.map { all -> all.values.filter { it.userId == userId }.sortedByDescending { it.day } }

    override suspend fun upsert(entity: ProgressEntryEntity) {
        rows.value = rows.value + ((entity.userId to entity.day) to entity)
    }

    override suspend fun find(userId: String, day: String): ProgressEntryEntity? = rows.value[userId to day]

    override suspend fun getPending(userId: String): List<ProgressEntryEntity> =
        rows.value.values.filter { it.userId == userId && it.syncStatus == "PENDING" }.sortedBy { it.day }

    override suspend fun delete(userId: String, day: String) {
        rows.value = rows.value - (userId to day)
    }

    override suspend fun deleteSynced(userId: String, from: String, to: String) {
        rows.value = rows.value.filterValues {
            !(it.userId == userId && it.syncStatus == "SYNCED" && it.day >= from && it.day <= to)
        }
    }

    override suspend fun deleteSyncedOfOthers(userId: String) {
        rows.value = rows.value.filterValues { it.userId == userId || it.syncStatus != "SYNCED" }
    }
}

private class FakeProgressClient : ProgressGrpcServiceClient {
    var failure: DomainError? = null
    var stored: List<ProgressEntryProto> = emptyList()
    var requested: ListProgressRequest? = null
    var onSave: suspend () -> Unit = {}
    val saved = mutableListOf<ProgressEntryProto>()

    override suspend fun save(request: SaveProgressEntryRequest) {
        failure?.let { throw it }
        saved.add(request.entry)
        onSave()
    }

    override suspend fun list(request: ListProgressRequest): ListProgressResponse {
        failure?.let { throw it }
        requested = request
        return ListProgressResponse(stored)
    }
}
