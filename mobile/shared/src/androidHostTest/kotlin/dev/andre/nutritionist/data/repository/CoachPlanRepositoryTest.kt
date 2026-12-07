package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.domain.model.CoachingEvent
import androidx.room.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import dev.andre.nutritionist.data.local.AppDatabase
import dev.andre.nutritionist.data.remote.CoachingRemoteDataSource
import dev.andre.nutritionist.domain.coroutines.DefaultCoroutineDispatchers
import dev.andre.nutritionist.domain.model.ClientTargets
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.Entitlement
import dev.andre.nutritionist.domain.model.MealPlanDay
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.PlanAssignmentStatus
import dev.andre.nutritionist.domain.model.PlanItemType
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CoachPlanRepositoryTest {

    private lateinit var database: AppDatabase
    private val remote = FakeRemote()

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder<AppDatabase>(RuntimeEnvironment.getApplication())
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun repository() =
        CoachPlanRepositoryImpl(database.assignedPlanDao(), remote, DefaultCoroutineDispatchers())

    @Test
    fun keepsOnlyTheClientsAssignmentsAndRemembersAppliedDays() = runTest {
        val repository = repository()
        remote.assignments = listOf(assignment("mine", student = "me"), assignment("coached", student = "client"))

        repository.refresh(UserId("me")).getOrThrow()
        repository.markDayApplied(PlanAssignmentId("mine"), 1)
        repository.refresh(UserId("me")).getOrThrow()

        val stored = repository.observeClientAssignments(UserId("me")).first().single()
        assertEquals("mine", stored.id.raw)
        assertEquals(setOf(1), stored.appliedDays)
        assertEquals(listOf("Творог"), stored.plan.days.single().items.map { it.nameSnapshot })
        assertEquals(LocalDate(2026, 12, 1), stored.startDate)
        assertTrue(repository.observeClientAssignments(UserId("client")).first().isEmpty())
    }

    @Test
    fun removesDishesWhenAccessEndsAndDropsAssignmentsTheServerNoLongerReturns() = runTest {
        val repository = repository()
        remote.assignments = listOf(assignment("first", student = "me"), assignment("second", student = "me"))
        repository.refresh(UserId("me")).getOrThrow()

        remote.assignments = listOf(assignment("first", student = "me").copy(hasAccess = false))
        repository.refresh(UserId("me")).getOrThrow()

        val stored = repository.observeClientAssignments(UserId("me")).first().single()
        assertEquals("first", stored.id.raw)
        assertTrue(stored.plan.days.isEmpty())
    }

    @Test
    fun keepsStoredAssignmentsWhenTheServerCannotBeReached() = runTest {
        val repository = repository()
        remote.assignments = listOf(assignment("mine", student = "me"))
        repository.refresh(UserId("me")).getOrThrow()

        remote.failure = IllegalStateException("offline")

        assertTrue(repository.refresh(UserId("me")).isFailure)
        assertEquals(1, repository.observeClientAssignments(UserId("me")).first().size)
    }

    private fun assignment(id: String, student: String): PlanAssignment {
        val planId = MealPlanTemplateId("plan")
        val item = MealPlanItem(
            id = MealPlanItemId("item"),
            planId = planId,
            dayNumber = 1,
            mealSlot = MealType.BREAKFAST,
            itemType = PlanItemType.PRODUCT,
            itemId = "product",
            nameSnapshot = "Творог",
            weightGrams = 150.0,
            nutrition = NutritionFacts(calories = 180.0),
        )
        return PlanAssignment(
            id = PlanAssignmentId(id),
            linkId = CoachLinkId("link"),
            coachId = UserId("coach"),
            studentId = UserId(student),
            status = PlanAssignmentStatus.ACCEPTED,
            plan = MealPlanTemplate(
                id = planId,
                authorId = UserId("coach"),
                title = "Сушка",
                durationDays = 1,
                days = listOf(MealPlanDay(dayNumber = 1, items = listOf(item))),
            ),
            startDate = LocalDate(2026, 12, 1),
            hasAccess = true,
        )
    }

    private class FakeRemote : CoachingRemoteDataSource {
        override suspend fun listCoachingEvents(): Result<List<CoachingEvent>> = Result.success(emptyList())

        var assignments: List<PlanAssignment> = emptyList()
        var failure: Throwable? = null

        override suspend fun listAssignments(): Result<List<PlanAssignment>> =
            failure?.let { Result.failure(it) } ?: Result.success(assignments)

        private fun <T> unused(): Result<T> = Result.failure(UnsupportedOperationException("Not used"))

        override suspend fun requestCoach(coachId: UserId, canViewDiary: Boolean): Result<CoachStudentLink> = unused()
        override suspend fun updateDiaryAccess(linkId: CoachLinkId, canViewDiary: Boolean): Result<CoachStudentLink> =
            unused()
        override suspend fun endLink(linkId: CoachLinkId): Result<CoachStudentLink> = unused()
        override suspend fun assign(
            linkId: CoachLinkId,
            planId: MealPlanTemplateId,
            note: String,
            suggestedStartDate: LocalDate?,
            dayOffsets: List<Int>,
            placeOnDate: Boolean,
        ): Result<PlanAssignment> = unused()
        override suspend fun respond(
            assignmentId: PlanAssignmentId,
            accept: Boolean,
            startDate: LocalDate?,
        ): Result<PlanAssignment> = unused()
        override suspend fun cancel(assignmentId: PlanAssignmentId): Result<PlanAssignment> = unused()
        override suspend fun listEntitlements(): Result<List<Entitlement>> = unused()
        override suspend fun getClientTargets(clientId: UserId): Result<ClientTargets> = unused()
    }
}
