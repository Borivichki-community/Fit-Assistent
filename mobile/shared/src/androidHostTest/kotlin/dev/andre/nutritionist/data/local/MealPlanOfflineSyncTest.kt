package dev.andre.nutritionist.data.local

import androidx.room.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import dev.andre.nutritionist.data.repository.MealPlanRepositoryImpl
import dev.andre.nutritionist.domain.coroutines.DefaultCoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PagedResult
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.FakeRecipeRemoteDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MealPlanOfflineSyncTest {

    private val me = UserId("me")
    private val original = MealPlanTemplate(MealPlanTemplateId("plan"), me, title = "Неделя", version = 1L)
    private val offline = DomainError.NetworkUnavailable("offline")
    private val remote = FakeRecipeRemoteDataSource()
    private lateinit var database: AppDatabase
    private lateinit var repository: MealPlanRepositoryImpl

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder<AppDatabase>(RuntimeEnvironment.getApplication())
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        repository = MealPlanRepositoryImpl(database.localMealPlanDao(), remote, DefaultCoroutineDispatchers())
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun `edit without network is kept and sent later with the same key`() = runTest {
        remote.updateMealPlanHandler = { Result.failure(offline) }

        val saved = repository.updateMealPlan(original.copy(title = "Неделя без сети")).getOrThrow()

        assertTrue(saved.isPendingSync)
        // Старая копия с сервера не затирает неотправленное изменение.
        remote.searchMealPlansHandler = { Result.success(PagedResult(listOf(original), null, 1)) }
        assertEquals("Неделя без сети", repository.searchMealPlans().getOrThrow().items.single().title)
        assertTrue(repository.syncPendingMealPlans(me).isFailure)

        remote.updateMealPlanHandler = { Result.success(it.copy(version = 2L)) }
        assertTrue(repository.syncPendingMealPlans(me).isSuccess)

        assertEquals(1, remote.updatedMealPlanKeys.distinct().size)
        assertFalse(repository.getCachedMealPlans().getOrThrow().single().isPendingSync)
    }

    @Test
    fun `plan created without network gets the server id later and keeps later edits`() = runTest {
        remote.createMealPlanHandler = { Result.failure(offline) }
        val draft = MealPlanTemplate(MealPlanTemplateId("draft"), me, title = "Черновик")

        val created = repository.saveMealPlan(draft).getOrThrow()
        assertTrue(created.isPendingSync)
        repository.updateMealPlan(created.copy(title = "Черновик 2")).getOrThrow()
        assertEquals(listOf("Черновик 2"), repository.getCachedMealPlans().getOrThrow().map { it.title })
        assertTrue(remote.updatedMealPlanKeys.isEmpty())
        assertTrue(repository.syncPendingMealPlans(me).isFailure)

        remote.createMealPlanHandler = { Result.success(it.copy(id = MealPlanTemplateId("server"), version = 1L)) }
        remote.updateMealPlanHandler = { Result.success(it.copy(version = 2L)) }
        assertTrue(repository.syncPendingMealPlans(me).isSuccess)

        val saved = repository.getCachedMealPlans().getOrThrow().single()
        assertEquals("server" to "Черновик 2", saved.id.raw to saved.title)
        assertFalse(saved.isPendingSync)
    }

    @Test
    fun `plan deleted without network disappears and is deleted on the server later`() = runTest {
        remote.updateMealPlanHandler = { Result.success(it) }
        repository.updateMealPlan(original).getOrThrow()
        remote.deleteMealPlanHandler = { Result.failure(offline) }

        assertTrue(repository.deleteMealPlan(original.id).isSuccess)

        assertTrue(repository.getCachedMealPlans().getOrThrow().isEmpty())
        remote.searchMealPlansHandler = { Result.success(PagedResult(listOf(original), null, 1)) }
        assertTrue(repository.searchMealPlans().getOrThrow().items.isEmpty())
        assertTrue(repository.syncPendingMealPlans(me).isFailure)

        remote.deleteMealPlanHandler = { Result.success(Unit) }
        assertTrue(repository.syncPendingMealPlans(me).isSuccess)
        assertTrue(repository.getCachedMealPlans().getOrThrow().isEmpty())
        val calls = remote.deletedMealPlans
        assertTrue(repository.syncPendingMealPlans(me).isSuccess)
        assertEquals(calls, remote.deletedMealPlans)
    }

    @Test
    fun `rejected edit leaves the queue`() = runTest {
        remote.updateMealPlanHandler = { Result.failure(offline) }
        repository.updateMealPlan(original).getOrThrow()
        remote.updateMealPlanHandler = { Result.failure(DomainError.Forbidden("no access")) }

        assertTrue(repository.syncPendingMealPlans(me).isSuccess)
        val attempts = remote.updatedMealPlanKeys.size
        assertTrue(repository.syncPendingMealPlans(me).isSuccess)

        assertEquals(attempts, remote.updatedMealPlanKeys.size)
    }
}
