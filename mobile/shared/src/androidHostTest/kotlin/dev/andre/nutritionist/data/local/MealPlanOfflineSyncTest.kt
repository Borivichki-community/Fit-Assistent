package dev.andre.nutritionist.data.local

import androidx.room.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import dev.andre.nutritionist.data.repository.MealPlanRepositoryImpl
import dev.andre.nutritionist.domain.coroutines.DefaultCoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.MealPlanDay
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PlanItemType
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
    fun `new plan is saved at once under its own id and sent later`() = runTest {
        // Сервер не спрашивают, пока идёт сохранение: план готов сразу.
        remote.createMealPlanHandler = { error("The server must not be asked while saving") }
        val draft = MealPlanTemplate(MealPlanTemplateId("draft"), me, title = "Черновик")

        val created = repository.saveMealPlan(draft).getOrThrow()
        assertEquals(draft.id, created.id)
        repository.updateMealPlan(created.copy(title = "Черновик 2")).getOrThrow()
        assertEquals(listOf("Черновик 2"), repository.getCachedMealPlans().getOrThrow().map { it.title })
        assertEquals("Черновик 2", repository.getMealPlanById(draft.id).getOrThrow().title)
        assertTrue(remote.updatedMealPlanKeys.isEmpty())
        remote.createMealPlanHandler = { Result.failure(offline) }
        assertTrue(repository.syncPendingMealPlans(me).isFailure)

        remote.createMealPlanHandler = { Result.success(it.copy(version = 1L)) }
        assertTrue(repository.syncPendingMealPlans(me).isSuccess)

        val saved = repository.getCachedMealPlans().getOrThrow().single()
        assertEquals("draft" to "Черновик 2", saved.id.raw to saved.title)
        assertFalse(saved.isPendingSync)
    }

    @Test
    fun `plan changed while being created is then sent as an edit`() = runTest {
        val draft = MealPlanTemplate(MealPlanTemplateId("draft"), me, title = "Черновик")
        repository.saveMealPlan(draft).getOrThrow()
        val edits = mutableListOf<String>()
        remote.createMealPlanHandler = { sent ->
            repository.updateMealPlan(sent.copy(title = "Изменён")).getOrThrow()
            Result.success(sent.copy(version = 1L))
        }
        remote.updateMealPlanHandler = {
            edits.add(it.title)
            Result.success(it.copy(version = 2L))
        }

        assertTrue(repository.syncPendingMealPlans(me).isSuccess)

        assertEquals(listOf("Изменён"), edits)
        assertFalse(repository.getCachedMealPlans().getOrThrow().single().isPendingSync)
    }

    @Test
    fun `plan deleted without network disappears and is deleted on the server later`() = runTest {
        remote.updateMealPlanHandler = { Result.success(it) }
        repository.updateMealPlan(original).getOrThrow()
        repository.syncPendingMealPlans(me).getOrThrow()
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
    fun `search results without dishes keep the saved dishes`() = runTest {
        val dish = MealPlanItem(
            MealPlanItemId("item"), original.id, 1, MealType.BREAKFAST, PlanItemType.RECIPE, "recipe", "Каша",
            200.0, NutritionFacts(calories = 250.0),
        )
        remote.updateMealPlanHandler = { Result.success(it) }
        repository.updateMealPlan(original.copy(days = listOf(MealPlanDay(1, listOf(dish))))).getOrThrow()
        repository.syncPendingMealPlans(me).getOrThrow()
        remote.searchMealPlansHandler = { Result.success(PagedResult(listOf(original.copy(title = "С сервера")), null, 1)) }

        val found = repository.searchMealPlans().getOrThrow().items.single()

        assertEquals("С сервера" to listOf("Каша"), found.title to found.days.single().items.map { it.nameSnapshot })
        val cached = repository.getCachedMealPlans().getOrThrow().single()
        assertEquals(1, cached.days.single().items.size)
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
