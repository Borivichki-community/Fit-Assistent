package dev.andre.nutritionist.presentation.statistics

import dev.andre.nutritionist.domain.model.ActivityLevel
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.Gender
import dev.andre.nutritionist.domain.model.GoalType
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.NutritionGoal
import dev.andre.nutritionist.domain.model.NutritionStatistics
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.ProfileId
import dev.andre.nutritionist.domain.model.StatisticsPeriod
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.usecase.GetStatisticsUseCase
import dev.andre.nutritionist.fake.FakeDiaryRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class StatisticsFeatureTest {

    private val userId = UserId("user-self")
    private val diary = FakeDiaryRepository()
    private val profiles = SingleProfileRepository(profile())

    /** Среда, 4 ноября 2026 года. */
    private val clock = object : Clock {
        override fun now(): Instant = Instant.parse("2026-11-04T12:00:00Z")
    }
    private val useCase = GetStatisticsUseCase(
        diaryRepository = diary,
        profileRepository = profiles,
        dispatchers = TestCoroutineDispatchers(),
        clock = clock,
        timeZoneProvider = { TimeZone.UTC },
    )
    private val update = StatisticsUpdate()
    private val mapper = StatisticsUiStateMapper()

    @Test
    fun `week summary ignores planned days and compares spending with the same days of last week`() = runTest {
        seedTwoWeeks()

        val statistics = useCase(userId, StatisticsPeriod.WEEK).getOrThrow()

        assertEquals(LocalDate(2026, 11, 2), statistics.from)
        assertEquals(LocalDate(2026, 11, 8), statistics.to)
        assertEquals(7, statistics.days.size)
        assertEquals(1, statistics.days[4].entriesCount)
        assertEquals(3, statistics.summary.activeDaysCount)
        assertEquals(1500, statistics.summary.averageCalories)
        assertEquals(Money.fromRubles(900.0), statistics.summary.totalSpent)
        assertEquals(Money.fromRubles(4000.0), statistics.budgetLimit)
        assertEquals(Money.fromRubles(1000.0), statistics.previousSpent)
        assertEquals(1, statistics.summary.unpricedEntriesCount)
        assertEquals(1, diary.getRangeCallCount)
    }

    @Test
    fun `finished week is compared with the whole previous week`() = runTest {
        seedTwoWeeks()

        val statistics = useCase(userId, StatisticsPeriod.WEEK, LocalDate(2026, 10, 28)).getOrThrow()

        assertEquals(LocalDate(2026, 10, 26), statistics.from)
        assertEquals(Money.fromRubles(6000.0), statistics.summary.totalSpent)
        assertNull(statistics.previousSpent)
    }

    @Test
    fun `month covers every day of the month`() = runTest {
        seedTwoWeeks()

        val statistics = useCase(userId, StatisticsPeriod.MONTH).getOrThrow()

        assertEquals(LocalDate(2026, 11, 1), statistics.from)
        assertEquals(LocalDate(2026, 11, 30), statistics.to)
        assertEquals(30, statistics.days.size)
        // Сравниваются первые четыре дня октября, где записей нет.
        assertNull(statistics.previousSpent)
    }

    @Test
    fun `all time starts at the first diary record`() = runTest {
        seedTwoWeeks()

        val statistics = useCase(userId, StatisticsPeriod.ALL_TIME).getOrThrow()

        assertEquals(LocalDate(2026, 10, 26), statistics.from)
        assertEquals(LocalDate(2026, 11, 4), statistics.to)
        assertNull(statistics.previousSpent)
    }

    @Test
    fun `statistics stay available without a profile`() = runTest {
        profiles.profile = null
        seedTwoWeeks()

        val ui = success(useCase(userId, StatisticsPeriod.WEEK).getOrThrow())

        assertNull(ui.chart.normValue)
        assertNull(ui.chart.targetFraction)
        assertNull(ui.expenses.budget)
        assertEquals("Норма не задана", ui.calorieKpi.statusLabel)
        assertEquals("Бюджет не задан", ui.spendingKpi.statusLabel)
    }

    @Test
    fun `mapper builds the labels of the week screen from diary data`() = runTest {
        seedTwoWeeks()
        val statistics = useCase(userId, StatisticsPeriod.WEEK).getOrThrow()
        val state = StatisticsState(userId = userId, content = StatisticsState.Content.Success(statistics))

        val screen = mapper.map(state)
        val ui = assertIs<StatisticsUiState.Content.Success>(screen.content)

        assertEquals("2 — 8 ноября 2026", screen.rangeLabel)
        assertTrue(screen.canGoBack)
        assertFalse(screen.canGoForward)
        assertEquals("1 500", ui.calorieKpi.value)
        assertEquals("Ниже нормы", ui.calorieKpi.statusLabel)
        assertEquals("300", ui.spendingKpi.value)
        assertEquals("В рамках лимита", ui.spendingKpi.statusLabel)
        assertEquals("Калории за неделю", ui.chart.title)
        assertEquals("2 400 ккал/день", ui.chart.normValue)
        assertEquals("63% от плана", ui.chart.planShareLabel)
        assertEquals("Цель 2,4k", ui.chart.targetLineLabel)
        assertEquals("1 из 7", ui.chart.daysInNormValue)
        assertEquals(listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"), ui.chart.bars.map { it.label })
        assertEquals(listOf(false, false, true, false, false, false, false), ui.chart.bars.map { it.isSelected })
        assertEquals(CalorieBarKind.PLANNED, ui.chart.bars[4].kind)
        assertEquals("700", ui.chart.bars[4].valueLabel)
        assertNull(ui.chart.bars[5].valueLabel)
        assertEquals(3, ui.chart.details.size)
        assertEquals("Расходы за неделю", ui.expenses.title)
        assertEquals("900 ₽", ui.expenses.totalValue)
        assertEquals("-10% к прошлой", ui.expenses.deltaLabel)
        assertEquals(StatisticsTone.GOOD, ui.expenses.deltaTone)
        assertEquals("Лимит бюджета: 4 000 ₽", ui.expenses.budget?.limitLabel)
        assertEquals("Осталось 3 100 ₽", ui.expenses.budget?.balanceLabel)
        assertEquals(listOf("Завтраки", "Обеды", "Ужины"), ui.expenses.meals.map { it.title })
        assertEquals(listOf("200 ₽", "300 ₽", "400 ₽"), ui.expenses.meals.map { it.value })
        assertNotNull(ui.expenses.unpricedNote)
        assertEquals("Баланс БЖУ за 7 дней", ui.macros.title)
    }

    @Test
    fun `selected bar follows the user choice`() = runTest {
        seedTwoWeeks()
        val statistics = useCase(userId, StatisticsPeriod.WEEK).getOrThrow()
        val loaded = StatisticsState(userId = userId, content = StatisticsState.Content.Success(statistics))

        val selected = reduce(loaded, StatisticsEvent.Ui.BarSelected(LocalDate(2026, 11, 2)))
        val ui = assertIs<StatisticsUiState.Content.Success>(mapper.map(selected).content)

        assertEquals(LocalDate(2026, 11, 2), ui.chart.bars.single { it.isSelected }.date)
    }

    @Test
    fun `empty diary shows placeholders instead of zeros`() = runTest {
        val ui = success(useCase(userId, StatisticsPeriod.WEEK).getOrThrow())

        assertEquals("—", ui.calorieKpi.value)
        assertEquals("—", ui.spendingKpi.value)
        assertEquals("Нет записей", ui.calorieKpi.statusLabel)
        assertFalse(ui.chart.hasRecords)
        assertTrue(ui.chart.bars.none { it.isSelected })
        assertNull(ui.expenses.deltaLabel)
        assertEquals("Нет записей за период", ui.macros.summary)
    }

    @Test
    fun `long history is grouped by month`() = runTest {
        diary.addEntry(record("old", "2026-08-10", MealType.LUNCH, 2000.0, 300.0))
        diary.addEntry(record("new", "2026-11-02", MealType.LUNCH, 1800.0, 200.0))

        val ui = success(useCase(userId, StatisticsPeriod.ALL_TIME).getOrThrow(), StatisticsPeriod.ALL_TIME)

        assertEquals("Калории по месяцам", ui.chart.title)
        assertEquals(listOf("авг", "сен", "окт", "ноя"), ui.chart.bars.map { it.label })
        assertEquals(CalorieBarKind.EMPTY, ui.chart.bars[1].kind)
        assertEquals("1 800", ui.chart.bars.last().valueLabel)
    }

    @Test
    fun `navigation moves between periods and never into the future`() = runTest {
        seedTwoWeeks()
        val current = useCase(userId, StatisticsPeriod.WEEK).getOrThrow()
        val loaded = StatisticsState(userId = userId, content = StatisticsState.Content.Success(current))

        val forward = update.update(loaded, StatisticsEvent.Ui.NextClicked)
        assertNull(forward.state)
        assertTrue(forward.commands.isEmpty())

        val back = update.update(loaded, StatisticsEvent.Ui.PreviousClicked)
        val request = StatisticsRequest(userId, StatisticsPeriod.WEEK, LocalDate(2026, 11, 1))
        assertEquals(listOf<StatisticsCommand>(StatisticsCommand.Load(request)), back.commands)
        assertEquals(StatisticsState.Content.Loading, back.state?.content)
    }

    @Test
    fun `answers of a previous period are ignored`() = runTest {
        seedTwoWeeks()
        val statistics = useCase(userId, StatisticsPeriod.WEEK).getOrThrow()
        val monthState = reduce(StatisticsState(userId = userId), StatisticsEvent.Ui.PeriodSelected(StatisticsPeriod.MONTH))
        val weekRequest = StatisticsRequest(userId, StatisticsPeriod.WEEK, null)

        val next = update.update(monthState, StatisticsEvent.Internal.Loaded(weekRequest, statistics))

        assertNull(next.state)
    }

    @Test
    fun `reopening refreshes data in place and a failed refresh keeps it`() = runTest {
        seedTwoWeeks()
        val statistics = useCase(userId, StatisticsPeriod.WEEK).getOrThrow()
        val loaded = StatisticsState(userId = userId, content = StatisticsState.Content.Success(statistics))
        val request = StatisticsRequest(userId, StatisticsPeriod.WEEK, null)

        val reopened = update.update(loaded, StatisticsEvent.Ui.Opened(userId))
        assertIs<StatisticsState.Content.Success>(reopened.state?.content)
        assertEquals(
            listOf(StatisticsCommand.Load(request), StatisticsCommand.CheckNotifications(userId)),
            reopened.commands,
        )

        assertNull(update.update(loaded, StatisticsEvent.Internal.LoadFailed(request)).state)
        val failedFirstLoad = reduce(StatisticsState(userId = userId), StatisticsEvent.Internal.LoadFailed(request))
        assertEquals(StatisticsState.Content.Error, failedFirstLoad.content)
    }

    @Test
    fun `handler loads statistics and checks notifications`() = runTest {
        seedTwoWeeks()
        val handler = StatisticsCommandsFlowHandler(getStatistics = useCase, hasNotifications = { true })
        val request = StatisticsRequest(userId, StatisticsPeriod.WEEK, null)

        val events = handler.handle(
            flowOf(StatisticsCommand.Load(request), StatisticsCommand.CheckNotifications(userId)),
        ).toList()

        // Сохранённое на устройстве и затем ответ сервера.
        assertEquals(2, events.filterIsInstance<StatisticsEvent.Internal.Loaded>().size)
        assertEquals(
            true,
            events.filterIsInstance<StatisticsEvent.Internal.NotificationsChecked>().single().hasNotifications,
        )
    }

    @Test
    fun `handler shows saved records while the server is still silent`() = runTest {
        seedTwoWeeks()
        diary.getRangeGate = CompletableDeferred()
        val handler = StatisticsCommandsFlowHandler(getStatistics = useCase, hasNotifications = { false })
        val request = StatisticsRequest(userId, StatisticsPeriod.WEEK, null)

        val first = handler.handle(flowOf<StatisticsCommand>(StatisticsCommand.Load(request))).first()

        val shown = assertIs<StatisticsEvent.Internal.Loaded>(first)
        assertEquals(Money.fromRubles(900.0), shown.statistics.summary.totalSpent)
        assertEquals(Money.fromRubles(1000.0), shown.statistics.previousSpent)
    }

    @Test
    fun `handler reports a failed diary read`() = runTest {
        diary.shouldFailGetRange = IllegalStateException("offline")
        val handler = StatisticsCommandsFlowHandler(getStatistics = useCase, hasNotifications = { false })
        val request = StatisticsRequest(userId, StatisticsPeriod.WEEK, null)

        val events = handler.handle(flowOf<StatisticsCommand>(StatisticsCommand.Load(request))).toList()

        assertEquals(listOf<StatisticsEvent>(StatisticsEvent.Internal.LoadFailed(request)), events)
    }

    private fun reduce(state: StatisticsState, event: StatisticsEvent): StatisticsState =
        update.update(state, event).state ?: state

    private fun success(
        statistics: NutritionStatistics,
        period: StatisticsPeriod = StatisticsPeriod.WEEK,
    ): StatisticsUiState.Content.Success = assertIs(
        mapper.map(
            StatisticsState(
                userId = userId,
                period = period,
                content = StatisticsState.Content.Success(statistics),
            ),
        ).content,
    )

    private suspend fun seedTwoWeeks() {
        diary.addEntry(record("r1", "2026-11-02", MealType.BREAKFAST, 600.0, 200.0))
        diary.addEntry(record("r2", "2026-11-02", MealType.LUNCH, 1800.0, 300.0))
        diary.addEntry(record("r3", "2026-11-03", MealType.DINNER, 1600.0, 400.0))
        diary.addEntry(record("r4", "2026-11-04", MealType.SNACK, 500.0, null))
        diary.addEntry(record("planned", "2026-11-06", MealType.LUNCH, 700.0, 999.0))
        diary.addEntry(record("p1", "2026-10-26", MealType.LUNCH, 2000.0, 600.0))
        diary.addEntry(record("p2", "2026-10-28", MealType.LUNCH, 2100.0, 400.0))
        diary.addEntry(record("p3", "2026-10-30", MealType.LUNCH, 2200.0, 5000.0))
    }

    private fun record(id: String, date: String, type: MealType, calories: Double, rubles: Double?) = MealRecord(
        id = MealRecordId(id),
        mealType = type,
        recordedAt = Instant.parse("${date}T10:00:00Z"),
        sourceType = EntrySourceType.PRODUCT,
        nameSnapshot = "Блюдо",
        weightGrams = 200.0,
        nutrition = NutritionFacts(calories = calories, proteins = 30.0, fats = 10.0, carbs = 40.0),
        cost = rubles?.let { Money.fromRubles(it) },
        idempotencyKey = IdempotencyKey("idem-$id"),
        syncStatus = SyncStatus.SYNCED,
    )

    private fun profile() = Profile(
        id = ProfileId("profile"),
        userId = userId,
        heightCm = 180,
        weightKg = 75.0,
        gender = Gender.MALE,
        activityLevel = ActivityLevel.MODERATE,
        goalType = GoalType.MAINTAIN,
        nutritionGoal = NutritionGoal(
            targetCalories = 2400,
            targetProteinsGrams = 150.0,
            targetFatsGrams = 70.0,
            targetCarbsGrams = 250.0,
            targetWeightKg = 75.0,
        ),
        weeklyBudget = 4000.0,
        updatedAt = Instant.parse("2026-10-01T00:00:00Z"),
    )

    private class SingleProfileRepository(var profile: Profile?) : ProfileRepository {
        override fun observeProfile(userId: UserId): Flow<Profile?> = flowOf(profile)
        override suspend fun getProfile(userId: UserId): Profile? = profile
        override suspend fun refreshProfile(userId: UserId): Result<Unit> = Result.success(Unit)
        override suspend fun updateProfile(profile: Profile): Result<Profile> = Result.success(profile)
    }
}
