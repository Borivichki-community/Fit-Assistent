package dev.andre.nutritionist.presentation.export

import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.ReportPeriod
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.usecase.BuildDiaryReportUseCase
import dev.andre.nutritionist.fake.FakeDiaryRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

class DiaryReportTest {

    private val me = UserId("me")
    private val diary = FakeDiaryRepository()
    private val useCase = BuildDiaryReportUseCase(
        diaryRepository = diary,
        profileRepository = NoProfile(),
        dispatchers = TestCoroutineDispatchers(),
        clock = object : Clock {
            override fun now() = Instant.parse("2026-11-30T18:00:00Z")
        },
        timeZoneProvider = { TimeZone.UTC },
    )

    @Test
    fun `week report keeps only its days and orders meals`() = runTest {
        add("old", "2026-11-23T08:00:00Z", "Старое", MealType.BREAKFAST, price = 500.0)
        add("dinner", "2026-11-30T17:00:00Z", "Суп", MealType.DINNER, price = 120.0)
        add("breakfast", "2026-11-30T08:00:00Z", "Каша", MealType.BREAKFAST, price = null)
        add("yesterday", "2026-11-29T13:00:00Z", "Каша", MealType.LUNCH, price = 80.0)

        val report = assertNotNull(useCase(me, ReportPeriod.WEEK).getOrThrow())

        assertEquals(LocalDate(2026, 11, 24), report.analytics.fromDate)
        assertEquals(listOf(LocalDate(2026, 11, 29), LocalDate(2026, 11, 30)), report.days.map { it.totals.date })
        assertEquals(listOf("Каша", "Суп"), report.days.last().records.map { it.nameSnapshot })
        assertEquals("Каша" to 2, report.frequentDishes.first().let { it.name to it.times })
        assertEquals(Money.fromRubles(200.0), report.analytics.totalSpent)

        val document = DiaryReportFormatter { TimeZone.UTC }.format(report, "Анна")

        assertEquals("fitapp-2026-11-24-2026-11-30.pdf", document.fileName)
        assertContains(document.subtitle, "Анна")
        assertEquals("2 из 7", document.tiles.first().value)
        assertEquals(7, document.chart.bars.size)
        // Расходы по приёмам, частые блюда и по таблице на каждый день с записями.
        assertEquals(4, document.tables.size)
        val today = document.tables.last()
        assertEquals(today.columns.size, today.rows.first().size)
        assertEquals(listOf("08:00", "Завтрак", "Каша"), today.rows.first().take(3))
        assertEquals("—", today.rows.first().last())
        assertContains(document.footer, "Записи без цены (1)")
    }

    @Test
    fun `all time starts at the first record and an empty period gives no report`() = runTest {
        assertNull(useCase(me, ReportPeriod.MONTH).getOrThrow())

        add("first", "2026-09-01T10:00:00Z", "Плов", MealType.LUNCH, price = 100.0)
        val report = assertNotNull(useCase(me, ReportPeriod.ALL_TIME).getOrThrow())

        assertEquals(LocalDate(2026, 9, 1), report.analytics.fromDate)
        val chart = DiaryReportFormatter { TimeZone.UTC }.format(report, userName = null).chart
        assertEquals(31, chart.bars.size)
        assertNull(chart.targetFraction)
    }

    @Test
    fun `workouts and measurements alone make a report with their own tables`() = runTest {
        val workouts = object : dev.andre.nutritionist.domain.repository.ExerciseRepository {
            val all = listOf(
                dev.andre.nutritionist.domain.model.ExerciseRecord(
                    id = dev.andre.nutritionist.domain.model.ExerciseRecordId("w1"),
                    day = LocalDate(2026, 11, 29),
                    name = "Жим лёжа",
                    minutes = 10,
                    caloriesBurned = 60,
                    sets = listOf(dev.andre.nutritionist.domain.model.ExerciseSet(8, 60.0)),
                ),
            )
            override fun observeDay(day: LocalDate) = flowOf(all.filter { it.day == day })
            override fun observeRange(from: LocalDate, to: LocalDate) = flowOf(all.filter { it.day in from..to })
            override suspend fun save(record: dev.andre.nutritionist.domain.model.ExerciseRecord) = Result.success(Unit)
            override suspend fun delete(id: dev.andre.nutritionist.domain.model.ExerciseRecordId) = Result.success(Unit)
        }
        val measurements = object : dev.andre.nutritionist.domain.repository.ProgressRepository {
            override fun observe(userId: UserId) = flowOf(
                listOf(
                    dev.andre.nutritionist.domain.model.ProgressEntry(LocalDate(2026, 11, 30), weightKg = 71.5),
                    dev.andre.nutritionist.domain.model.ProgressEntry(LocalDate(2026, 11, 25), weightKg = 72.0),
                    dev.andre.nutritionist.domain.model.ProgressEntry(LocalDate(2026, 10, 1), weightKg = 75.0),
                ),
            )
            override suspend fun save(userId: UserId, entry: dev.andre.nutritionist.domain.model.ProgressEntry) = Result.success(Unit)
            override suspend fun refresh(userId: UserId, from: LocalDate, to: LocalDate) = Result.success(Unit)
            override suspend fun syncPending(userId: UserId) = Result.success(Unit)
        }
        val full = BuildDiaryReportUseCase(
            diaryRepository = diary,
            profileRepository = NoProfile(),
            dispatchers = TestCoroutineDispatchers(),
            exercises = workouts,
            progress = measurements,
            clock = object : Clock {
                override fun now() = Instant.parse("2026-11-30T18:00:00Z")
            },
            timeZoneProvider = { TimeZone.UTC },
        )

        val report = assertNotNull(full(me, ReportPeriod.WEEK).getOrThrow())
        assertEquals(1, report.exercises.size)
        assertEquals(listOf(LocalDate(2026, 11, 25), LocalDate(2026, 11, 30)), report.progress.map { it.day })

        val document = DiaryReportFormatter { TimeZone.UTC }.format(report, userName = null)
        val exercises = document.tables.single { it.title == "Упражнения" }
        assertEquals("Жим лёжа", exercises.rows.single()[1])
        assertEquals("8×60 кг", exercises.rows.single()[2])
        val progress = document.tables.single { it.title == "Мой прогресс" }
        assertEquals("вес 72 → 71,5 кг", progress.summary)
    }

    private suspend fun add(id: String, at: String, name: String, meal: MealType, price: Double?) {
        diary.addEntry(
            MealRecord(
                id = MealRecordId(id),
                mealType = meal,
                recordedAt = Instant.parse(at),
                sourceType = EntrySourceType.CUSTOM,
                nameSnapshot = name,
                weightGrams = 200.0,
                nutrition = NutritionFacts(300.0, 10.0, 8.0, 40.0),
                cost = price?.let { Money.fromRubles(it) },
                idempotencyKey = IdempotencyKey(id),
            ),
        )
    }

    private class NoProfile : ProfileRepository {
        override fun observeProfile(userId: UserId): Flow<Profile?> = flowOf(null)
        override suspend fun getProfile(userId: UserId): Profile? = null
        override suspend fun refreshProfile(userId: UserId): Result<Unit> = Result.success(Unit)
        override suspend fun updateProfile(profile: Profile): Result<Profile> = Result.success(profile)
    }
}
