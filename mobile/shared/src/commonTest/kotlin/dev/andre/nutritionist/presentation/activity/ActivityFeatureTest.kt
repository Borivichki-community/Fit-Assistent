package dev.andre.nutritionist.presentation.activity

import app.cash.turbine.test
import dev.andre.nutritionist.domain.activity.DayActivity
import dev.andre.nutritionist.domain.activity.HealthActivityGateway
import dev.andre.nutritionist.domain.activity.HealthAvailability
import dev.andre.nutritionist.domain.activity.HealthWorkout
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.repository.ExerciseRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ActivityFeatureTest {

    private val day = LocalDate(2026, 12, 7)
    private val dayMs = day.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
    private val update = ActivityUpdate { TimeZone.UTC }
    private val mapper = ActivityUiStateMapper()

    private fun ActivityState.on(event: ActivityEvent): ActivityState = update.update(this, event).state ?: this

    private fun opened(): ActivityState = ActivityState().on(ActivityEvent.Ui.DayChanged(dayMs))

    @Test
    fun `choosing a day observes its exercises and reads health once`() {
        val result = update.update(ActivityState(), ActivityEvent.Ui.DayChanged(dayMs))

        assertEquals(listOf(ActivityCommand.Observe(day), ActivityCommand.ReadHealth(day)), result.commands)
        assertEquals(emptyList(), update.update(requireNotNull(result.state), ActivityEvent.Ui.DayChanged(dayMs)).commands)
    }

    @Test
    fun `an exercise needs a name and sensible minutes and calories`() {
        val editing = opened().on(ActivityEvent.Ui.AddClicked)
        assertEquals("Укажите, что вы делали", editing.on(ActivityEvent.Ui.SaveClicked).editor?.error)

        val named = editing.on(ActivityEvent.Ui.FieldChanged(EditorField.NAME, "Бег"))
        assertTrue(requireNotNull(named.on(ActivityEvent.Ui.SaveClicked).editor?.error).startsWith("Сколько минут"))

        val ready = named.on(ActivityEvent.Ui.FieldChanged(EditorField.MINUTES, "30"))
            .on(ActivityEvent.Ui.FieldChanged(EditorField.CALORIES, "250"))
        val saving = update.update(ready, ActivityEvent.Ui.SaveClicked)
        val saved = (saving.commands.single() as ActivityCommand.Save).record
        assertEquals("Бег", saved.name)
        assertEquals(30, saved.minutes)
        assertEquals(250, saved.caloriesBurned)
        assertEquals(day, saved.day)
        assertEquals(null, requireNotNull(requireNotNull(saving.state).on(ActivityEvent.Internal.Saved)).editor)
    }

    @Test
    fun `the health button asks for the right thing`() {
        val needsPermission = opened().on(ActivityEvent.Internal.HealthChecked(day, HealthState.Blocked(HealthAvailability.NEEDS_PERMISSION)))
        assertEquals(listOf(ActivityNews.RequestHealthPermission), update.update(needsPermission, ActivityEvent.Ui.ConnectHealthClicked).news)

        val needsInstall = opened().on(ActivityEvent.Internal.HealthChecked(day, HealthState.Blocked(HealthAvailability.NEEDS_INSTALL)))
        assertEquals(listOf(ActivityNews.OpenHealthInstall), update.update(needsInstall, ActivityEvent.Ui.ConnectHealthClicked).news)

        assertEquals(
            listOf<ActivityCommand>(ActivityCommand.ReadHealth(day)),
            update.update(needsPermission, ActivityEvent.Ui.HealthPermissionAnswered).commands,
        )
    }

    @Test
    fun `the mapper sums exercises and shows the health summary`() {
        val exercises = listOf(
            ExerciseRecord(ExerciseRecordId("1"), day, "Бег", 30, 250),
            ExerciseRecord(ExerciseRecordId("2"), day, "Йога", 45, 0),
        )
        val state = opened()
            .on(ActivityEvent.Internal.ExercisesLoaded(day, exercises))
            .on(
                ActivityEvent.Internal.HealthChecked(
                    day,
                    HealthState.Loaded(DayActivity(12345, 420, listOf(HealthWorkout("Ходьба", 40, 150)))),
                ),
            )

        val ui = mapper.map(state)

        assertEquals(listOf("30 мин · 250 ккал", "45 мин"), ui.exercises.map { it.subtitle })
        assertEquals("Упражнения: сожжено 250 ккал", ui.totalLabel)
        val summary = assertIs<HealthUi.Summary>(ui.health)
        assertEquals("Шаги: 12 345", summary.stepsLabel)
        assertEquals(listOf("Ходьба · 40 мин · 150 ккал"), summary.workouts)
    }

    @Test
    fun `handler saves, observes and reports when health is blocked`() = runTest {
        val repository = FakeExerciseRepository()
        val gateway = object : HealthActivityGateway {
            override suspend fun availability() = HealthAvailability.NEEDS_PERMISSION
            override suspend fun readDay(day: LocalDate): Result<DayActivity> = Result.failure(IllegalStateException())
        }
        val handler = ActivityCommandsFlowHandler(repository, gateway)

        handler.handle(flowOf(ActivityCommand.ReadHealth(day), ActivityCommand.Save(ExerciseRecord(ExerciseRecordId("1"), day, "Бег", 30, 250)))).test {
            val events = listOf(awaitItem(), awaitItem())
            assertTrue(events.contains(ActivityEvent.Internal.Saved))
            assertTrue(events.contains(ActivityEvent.Internal.HealthChecked(day, HealthState.Blocked(HealthAvailability.NEEDS_PERMISSION))))
            awaitComplete()
        }
        assertEquals(1, repository.items.value.size)
    }

    @Test
    fun `without Health Connect the phone sensor asks for permission and shows only steps`() {
        val blocked = opened().on(ActivityEvent.Internal.HealthChecked(day, HealthState.Blocked(HealthAvailability.NEEDS_SENSOR_PERMISSION)))
        assertEquals(listOf(ActivityNews.RequestStepSensorPermission), update.update(blocked, ActivityEvent.Ui.ConnectHealthClicked).news)

        val counted = opened().on(
            ActivityEvent.Internal.HealthChecked(
                day,
                HealthState.Loaded(DayActivity(4200, 0, emptyList(), dev.andre.nutritionist.domain.activity.ActivitySource.PHONE_SENSOR)),
            ),
        )
        val summary = assertIs<HealthUi.Summary>(mapper.map(counted).health)
        assertEquals("Шаги (датчик телефона): 4 200", summary.stepsLabel)
    }

    private class FakeExerciseRepository : ExerciseRepository {
        val items = MutableStateFlow<List<ExerciseRecord>>(emptyList())
        override fun observeDay(day: LocalDate): Flow<List<ExerciseRecord>> = items.map { all -> all.filter { it.day == day } }
        override suspend fun save(record: ExerciseRecord): Result<Unit> {
            items.value = items.value + record
            return Result.success(Unit)
        }
        override suspend fun delete(id: ExerciseRecordId): Result<Unit> {
            items.value = items.value.filterNot { it.id == id }
            return Result.success(Unit)
        }
    }
}
