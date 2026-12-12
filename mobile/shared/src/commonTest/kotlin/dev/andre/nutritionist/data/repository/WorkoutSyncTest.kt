package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.coaching.DiaryWriteTarget
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.model.ExerciseSet
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.FakeExerciseDao
import dev.andre.nutritionist.fake.FakeSyncScheduler
import dev.andre.nutritionist.fake.FakeWorkoutRemote
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkoutSyncTest {
    private val me = UserId("me")
    private val client = UserId("client")
    private val day = LocalDate(2026, 12, 8)
    private val testScheduler = TestCoroutineScheduler()
    private val dao = FakeExerciseDao()
    private val remote = FakeWorkoutRemote()
    private val sync = FakeSyncScheduler()
    private val own = ExerciseRepositoryImpl(dao, TestCoroutineDispatchers(UnconfinedTestDispatcher(testScheduler)), UserIdProvider { me }, remote, sync)
    private val target = DiaryWriteTarget()
    private val repository = TargetAwareExerciseRepository(own, target, remote)

    private fun bench(id: String, weight: Double) = ExerciseRecord(
        id = ExerciseRecordId(id),
        day = day,
        name = "Жим лёжа",
        minutes = 8,
        caloriesBurned = 53,
        cardId = ExerciseCardId("bench"),
        sets = listOf(ExerciseSet(8, weight), ExerciseSet(8, weight)),
    )

    @Test
    fun `a workout logged offline stays on the phone and reaches the diary server later`() = runTest(testScheduler) {
        remote.online = false
        repository.save(bench("w1", 60.0)).getOrThrow()
        assertTrue(dao.getById("w1")?.pendingSync == true)
        assertEquals(1, sync.scheduleCallCount)

        remote.online = true
        repository.syncPending().getOrThrow()
        assertEquals(60.0, remote.byUser[me]?.get("w1")?.sets?.first()?.weightKg)
        assertTrue(dao.getById("w1")?.pendingSync == false)
    }

    @Test
    fun `a change and a deletion made by the coach on the server show up when the day opens`() = runTest(testScheduler) {
        repository.save(bench("w1", 60.0)).getOrThrow()
        repository.save(bench("w2", 40.0)).getOrThrow()
        remote.byUser.getValue(me)["w1"] = bench("w1", 62.5)
        remote.byUser.getValue(me).remove("w2")

        val shown = repository.observeDay(day).first()
        assertEquals(listOf(62.5), shown.map { it.sets.first().weightKg })
    }

    @Test
    fun `the coach sees, changes and deletes client workouts through the same repository`() = runTest(testScheduler) {
        remote.byUser[client] = mutableMapOf("c1" to bench("c1", 50.0))
        target.writeForClient(DiaryWriteTarget.Client(client, editingWorkout = bench("c1", 50.0), day = day))

        assertEquals(listOf("c1"), repository.observeDay(day).first().map { it.id.raw })
        assertEquals(50.0, repository.getRecord(ExerciseRecordId("c1"))?.sets?.first()?.weightKg)
        repository.save(bench("c1", 55.0)).getOrThrow()
        assertEquals(55.0, remote.byUser.getValue(client).getValue("c1").sets.first().weightKg)
        // Своя база тренера не трогается.
        assertNull(dao.getById("c1"))

        repository.delete(ExerciseRecordId("c1")).getOrThrow()
        assertTrue(remote.byUser.getValue(client).isEmpty())

        target.writeOwn()
        assertTrue(repository.observeDay(day).first().isEmpty())
    }
}
