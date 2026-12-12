package dev.andre.nutritionist.data.local

import androidx.room.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import dev.andre.nutritionist.data.repository.MealPlanRepositoryImpl
import dev.andre.nutritionist.domain.coroutines.DefaultCoroutineDispatchers
import dev.andre.nutritionist.domain.model.MealPlanDay
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PagedResult
import dev.andre.nutritionist.domain.model.PlanItemType
import dev.andre.nutritionist.domain.model.PlanKind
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

/**
 * Журнал 11.12, 21:24:59: план упражнений создан, упражнение добавлено, а после загрузки списка с сервера 1.3
 * план оказался во вкладке «Питание». Такой сервер отдаёт вид пустым, а упражнение — типом UNSPECIFIED.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class OldServerWorkoutPlanTest {

    private val me = UserId("me")
    private val planId = MealPlanTemplateId("workout")
    private val exercise = MealPlanItem(
        MealPlanItemId("squat"), planId, 1, MealType.SNACK, PlanItemType.EXERCISE, "card-squat", "Приседания",
        0.0, NutritionFacts.ZERO,
    )
    private val workout = MealPlanTemplate(
        planId, me, title = "да", kind = PlanKind.WORKOUT, days = listOf(MealPlanDay(1, listOf(exercise))),
    )
    /** Так этот план возвращает сервер 1.3. */
    private val asOldServerSees = workout.copy(
        kind = PlanKind.MEAL,
        version = 1L,
        days = listOf(MealPlanDay(1, listOf(exercise.copy(itemType = PlanItemType.UNSPECIFIED)))),
    )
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
    fun `workout plan stays a workout plan after the list is loaded from the old server`() = runTest {
        remote.createMealPlanHandler = { Result.success(asOldServerSees) }
        repository.saveMealPlan(workout).getOrThrow()
        repository.syncPendingMealPlans(me).getOrThrow()
        remote.searchMealPlansHandler = { Result.success(PagedResult(listOf(asOldServerSees), null, 1)) }
        remote.getMealPlanHandler = { _ -> Result.success(asOldServerSees) }

        val listed = repository.searchMealPlans().getOrThrow().items.single()
        val opened = repository.getMealPlanById(planId).getOrThrow()
        val cached = repository.getCachedMealPlans().getOrThrow().single()

        for (plan in listOf(listed, opened, cached)) {
            assertEquals(PlanKind.WORKOUT, plan.kind)
            assertEquals(listOf(PlanItemType.EXERCISE), plan.days.single().items.map { it.itemType })
        }
    }

    @Test
    fun `plan from a coach with only exercises is a workout plan without a device copy`() = runTest {
        remote.getMealPlanHandler = { _ -> Result.success(asOldServerSees.copy(authorId = UserId("coach"))) }

        val opened = repository.getMealPlanById(planId).getOrThrow()

        assertEquals(PlanKind.WORKOUT, opened.kind)
        assertEquals(PlanItemType.EXERCISE, opened.days.single().items.single().itemType)
    }

    @Test
    fun `recipes from the server keep their type and the plan stays a meal plan`() = runTest {
        val dish = exercise.copy(id = MealPlanItemId("soup"), itemType = PlanItemType.RECIPE, nameSnapshot = "Суп")
        remote.getMealPlanHandler = { _ ->
            Result.success(asOldServerSees.copy(days = listOf(MealPlanDay(1, listOf(dish)))))
        }

        val opened = repository.getMealPlanById(planId).getOrThrow()

        assertEquals(PlanKind.MEAL, opened.kind)
        assertEquals(PlanItemType.RECIPE, opened.days.single().items.single().itemType)
    }
}
