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
    // Сегодня — среда 9 декабря, выбранный день — понедельник 7-е.
    private val mapper = ActivityUiStateMapper { LocalDate(2026, 12, 9) }

    private fun ActivityState.on(event: ActivityEvent): ActivityState = update.update(this, event).state ?: this

    private fun opened(): ActivityState = ActivityState().on(ActivityEvent.Ui.DayChanged(dayMs))

    @Test
    fun `choosing a day observes its exercises and reads health once`() {
        val result = update.update(ActivityState(), ActivityEvent.Ui.DayChanged(dayMs))

        assertEquals(listOf(ActivityCommand.Observe(day), ActivityCommand.ReadHealth(day), ActivityCommand.ObserveWeek(day)), result.commands)
        assertEquals(emptyList(), update.update(requireNotNull(result.state), ActivityEvent.Ui.DayChanged(dayMs)).commands)
    }

    @Test
    fun `a bar of the same week switches the day without observing the week again`() {
        val tuesday = LocalDate(2026, 12, 8)
        val result = update.update(opened(), ActivityEvent.Ui.DaySelected(tuesday))

        assertEquals(tuesday, result.state?.day)
        assertEquals(listOf(ActivityCommand.Observe(tuesday), ActivityCommand.ReadHealth(tuesday)), result.commands)
    }

    @Test
    fun `a date from the calendar in another week observes that week`() {
        val picked = LocalDate(2026, 11, 20)
        val utc = picked.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        val result = update.update(opened(), ActivityEvent.Ui.DatePicked(utc))

        assertEquals(picked, result.state?.day)
        assertEquals(
            listOf(ActivityCommand.Observe(picked), ActivityCommand.ReadHealth(picked), ActivityCommand.ObserveWeek(picked)),
            result.commands,
        )
    }

    @Test
    fun `the week runs Monday to Sunday with the chosen day marked and future days locked`() {
        val ui = mapper.map(opened().on(ActivityEvent.Internal.ExercisesLoaded(day, emptyList())))

        assertEquals(listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"), ui.week.map { it.label })
        assertEquals(listOf(true, false, false, false, false, false, false), ui.week.map { it.isToday })
        assertEquals(listOf(false, false, false, true, true, true, true), ui.week.map { it.isFuture })
        assertEquals(day, ui.week.first().day)
        assertEquals("Пн, 7 декабря", ui.dayTitle)
        assertEquals("Сегодня", mapper.map(ActivityState().on(ActivityEvent.Ui.DaySelected(LocalDate(2026, 12, 9)))).dayTitle)
        assertEquals("Вчера", mapper.map(ActivityState().on(ActivityEvent.Ui.DaySelected(LocalDate(2026, 12, 8)))).dayTitle)
    }

    @Test
    fun `steps without active calories are estimated by profile weight`() {
        val sensor = DayActivity(steps = 2114, activeCalories = 0, workouts = emptyList(), source = dev.andre.nutritionist.domain.activity.ActivitySource.PHONE_SENSOR)
        val state = opened().on(ActivityEvent.Internal.HealthChecked(day, HealthState.Loaded(sensor), bodyWeightKg = 80.0))
        val ui = mapper.map(state)

        // 2114 шагов × 80 кг × 0,0005 ≈ 85 ккал.
        assertEquals("≈ 85", ui.ring.activeCalories)
        assertEquals("Сожжено 85 ккал", ui.ring.burnedLabel)
        val summary = assertIs<HealthUi.Summary>(ui.health)
        assertEquals("Активные калории: ≈ 85 ккал, по шагам", summary.caloriesLabel)

        // Калории из Health Connect не подменяются оценкой.
        val connected = state.on(ActivityEvent.Internal.HealthChecked(day, HealthState.Loaded(sensor.copy(activeCalories = 120))))
        assertEquals("120", mapper.map(connected).ring.activeCalories)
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
    fun `handler deletes and reports when health is blocked`() = runTest {
        val repository = FakeExerciseRepository()
        val gateway = object : HealthActivityGateway {
            override suspend fun availability() = HealthAvailability.NEEDS_PERMISSION
            override suspend fun readDay(day: LocalDate): Result<DayActivity> = Result.failure(IllegalStateException())
        }
        val handler = ActivityCommandsFlowHandler(repository, gateway)

        repository.save(ExerciseRecord(ExerciseRecordId("1"), day, "Бег", 30, 250))
        handler.handle(flowOf(ActivityCommand.ReadHealth(day), ActivityCommand.Delete(ExerciseRecordId("1")))).test {
            assertEquals(ActivityEvent.Internal.HealthChecked(day, HealthState.Blocked(HealthAvailability.NEEDS_PERMISSION)), awaitItem())
            awaitComplete()
        }
        assertEquals(0, repository.items.value.size)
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
