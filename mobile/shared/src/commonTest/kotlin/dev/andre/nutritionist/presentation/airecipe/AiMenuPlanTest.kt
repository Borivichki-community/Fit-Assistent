package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.model.MealPlan
import dev.andre.nutritionist.domain.model.MenuDraft
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.MenuDraftStore
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.TargetPeriod
import dev.andre.nutritionist.domain.usecase.GenerateBudgetMenuUseCase
import dev.andre.nutritionist.domain.usecase.LogRecipeToDiaryUseCase
import dev.andre.nutritionist.fake.FakeCatalogRepository
import dev.andre.nutritionist.fake.FakeDiaryRepository
import dev.andre.nutritionist.fake.FakeRecipeRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class AiMenuPlanTest {

    private val update = AiRecipeUpdate(TimeZone.UTC)
    private val mapper = AiRecipeUiStateMapper(TimeZone.UTC)
    private val monday = LocalDate(2026, 11, 30)
    private val tuesday = LocalDate(2026, 12, 1)
    private val friday = LocalDate(2026, 12, 4)
    private val start = AiRecipeState(
        prompt = AiRecipePrompt(MealType.LUNCH, 2_000, planPeriod = AiPlanPeriod.DAY),
        dateEpochMs = Instant.parse("2026-11-30T09:00:00Z").toEpochMilliseconds(),
    )

    private fun dish(title: String, meal: MealType = MealType.LUNCH) = Recipe(
        id = RecipeId(title),
        title = title,
        mealType = meal,
        totalWeightGrams = 200.0,
        nutrition = NutritionFacts(100.0, 5.0, 5.0, 10.0),
    )

    private fun AiRecipeState.on(event: AiRecipeEvent): AiRecipeState = update.update(this, event).state ?: this

    private fun result(vararg days: List<Recipe>) = start.copy(
        content = AiRecipeState.Content.PlanSuccess(days.toList(), dates = listOf(monday, tuesday).take(days.size)),
    )

    private fun plan(state: AiRecipeState) = assertIs<AiRecipeState.Content.PlanSuccess>(state.content)

    @Test
    fun `each meal of the shown day is replaced added or left empty separately`() {
        val menu = result(listOf(dish("Каша", MealType.BREAKFAST), dish("Суп")), listOf(dish("Рыба", MealType.DINNER)))

        val second = menu.on(AiRecipeEvent.Ui.PlanDayShown(1))
        assertEquals(1, assertIs<AiRecipeUiState.Content.PlanSuccess>(mapper.map(second).content).selectedDay)
        val slots = assertIs<AiRecipeUiState.Content.PlanSuccess>(mapper.map(menu).content).days.first().slots
        assertEquals(MealType.entries.toList(), slots.map { it.type })
        assertTrue(slots.single { it.type == MealType.DINNER }.meals.isEmpty())

        val asked = update.update(menu, AiRecipeEvent.Ui.PlanSlotGenerateClicked(0, MealType.LUNCH, 1))
        val command = assertIs<AiRecipeCommand.GenerateSlot>(asked.commands.single())
        assertEquals(MealType.LUNCH, command.mealType)
        val swapped = requireNotNull(asked.state)
            .on(AiRecipeEvent.Internal.SlotGenerated(0, 1, dish("Плов")))
        assertEquals(listOf("Каша", "Плов"), plan(swapped).days.first().map { it.title })
        assertEquals(listOf("Рыба"), plan(swapped).days[1].map { it.title })

        val filling = swapped.on(AiRecipeEvent.Ui.PlanSlotGenerateClicked(0, MealType.DINNER, null))
        val filled = filling.on(AiRecipeEvent.Internal.SlotGenerated(0, null, dish("Омлет", MealType.DINNER)))
        assertEquals(listOf("Каша", "Плов", "Омлет"), plan(filled).days.first().map { it.title })
    }

    @Test
    fun `calendar picks any days and sends them with the request`() {
        val picked = start.on(AiRecipeEvent.Ui.PlanDateToggled(friday))

        assertEquals(listOf(monday, friday), picked.planDates(TimeZone.UTC))
        val configuring = assertIs<AiRecipeUiState.Content.Configuring>(mapper.map(picked).content)
        assertEquals(listOf("Пн 30", "Пт 4"), configuring.dates.filter { it.selected }.map { it.label })
        assertNull(configuring.preset)
        assertEquals("Выбрано дней: 2", mapper.map(picked).slot)
        assertEquals(AiPlanPeriod.DAY, assertIs<AiRecipeUiState.Content.Configuring>(mapper.map(start).content).preset)

        val generating = update.update(picked, AiRecipeEvent.Ui.GenerateClicked)
        val command = assertIs<AiRecipeCommand.Generate>(generating.commands.single())
        assertEquals(listOf(monday, friday), command.prompt.planDates)

        val done = requireNotNull(generating.state)
            .on(AiRecipeEvent.Internal.PlanGenerated(listOf(listOf(dish("Каша")), listOf(dish("Суп")))))
        assertEquals(listOf(monday, friday), plan(done).dates)
    }

    @Test
    fun `last day stays selected and a week is the limit`() {
        assertEquals(listOf(monday), start.on(AiRecipeEvent.Ui.PlanDateToggled(monday)).planDates(TimeZone.UTC))

        val week = start.on(AiRecipeEvent.Ui.PlanPeriodChanged(AiPlanPeriod.WEEK))
        val eighth = update.update(week, AiRecipeEvent.Ui.PlanDateToggled(LocalDate(2026, 12, 10)))

        assertNull(eighth.state)
        assertIs<AiRecipeNews.ShowSnackbar>(eighth.news.single())
    }

    @Test
    fun `one day is replaced while the others stay`() {
        val state = result(listOf(dish("Каша")), listOf(dish("Суп")))

        val asked = update.update(state, AiRecipeEvent.Ui.PlanDayRegenerateClicked(1))
        val command = assertIs<AiRecipeCommand.RegenerateDay>(asked.commands.single())
        assertEquals(listOf("Каша", "Суп"), command.excludedTitles)
        val busy = requireNotNull(asked.state)
        assertTrue(update.update(busy, AiRecipeEvent.Ui.AddPlanToDiaryClicked).commands.isEmpty())

        val replaced = busy.on(AiRecipeEvent.Internal.DayRegenerated(1, listOf(dish("Рагу")), isTemplate = true))

        assertEquals(listOf("Каша", "Рагу"), plan(replaced).days.flatten().map { it.title })
        assertEquals(listOf(2), plan(replaced).templateDays)
        assertNull(plan(replaced).regeneratingDay)
        val failed = busy.on(AiRecipeEvent.Internal.DayRegenerationFailed(RuntimeException("boom")))
        assertEquals(listOf("Каша", "Суп"), plan(failed).days.flatten().map { it.title })
    }

    @Test
    fun `removed dish is not added and an empty menu cannot be added`() {
        val state = result(listOf(dish("Каша", MealType.BREAKFAST), dish("Суп")))

        val trimmed = state.on(AiRecipeEvent.Ui.PlanMealRemoved(0, 0))
        val command = update.update(trimmed, AiRecipeEvent.Ui.AddPlanToDiaryClicked).commands.single()

        assertEquals(
            listOf("Суп"),
            assertIs<AiRecipeCommand.AddPlanToDiary>(command).days.single().meals.map { it.title },
        )
        val shown = assertIs<AiRecipeUiState.Content.PlanSuccess>(mapper.map(trimmed).content)
        assertEquals("Добавить в дневник (1)", shown.addLabel)
        assertEquals(listOf("Суп · 200 ккал"), shown.days.single().slots.flatMap { it.meals }.map { it.label })

        val empty = trimmed.on(AiRecipeEvent.Ui.PlanMealRemoved(0, 0))
        assertTrue(update.update(empty, AiRecipeEvent.Ui.AddPlanToDiaryClicked).commands.isEmpty())
    }

    @Test
    fun `menu is written on its dates and a failure keeps only the rest`() = runTest {
        val diary = FakeDiaryRepository()
        val dispatchers = TestCoroutineDispatchers()
        val catalog = FakeCatalogRepository()
        val handler = AiRecipeCommandsFlowHandler(
            GenerateBudgetMenuUseCase(FakeRecipeRepository(), catalog, dispatchers),
            catalog,
            LogRecipeToDiaryUseCase(diary, dispatchers),
            timeZone = TimeZone.UTC,
        )
        val command = AiRecipeCommand.AddPlanToDiary(
            listOf(PlannedDay(monday, listOf(dish("Каша"))), PlannedDay(tuesday, listOf(dish("Суп")))),
        )
        diary.failOnAddCallNumber = 2

        val failed = handler.handle(flowOf<AiRecipeCommand>(command)).toList().single()

        assertEquals(
            listOf(emptyList(), listOf("Суп")),
            assertIs<AiRecipeEvent.Internal.PlanSaveFailed>(failed).remaining.map { day -> day.map { it.title } },
        )
        val recorded = diary.addedRecords.single().recordedAt.toLocalDateTime(TimeZone.UTC)
        assertEquals(monday to 12, recorded.date to recorded.hour)
    }

    @Test
    fun `own dish joins a day and survives replacing it and regenerating all days`() {
        val own = dish("Мой омлет")
        val opened = result(listOf(dish("Каша")), listOf(dish("Суп")))
            .copy(prompt = start.prompt.copy(planDates = listOf(monday, tuesday)))
            .on(AiRecipeEvent.Ui.OwnDishClicked(1))
            .on(AiRecipeEvent.Internal.OwnDishesLoaded(listOf(own, dish("Мой салат"))))
            .on(AiRecipeEvent.Ui.OwnDishQueryChanged("омл"))
            .on(AiRecipeEvent.Ui.OwnDishMealSelected(MealType.BREAKFAST))
        val picker = requireNotNull(assertIs<AiRecipeUiState.Content.PlanSuccess>(mapper.map(opened).content).picker)
        assertEquals(listOf("Мой омлет"), picker.dishes.map { it.title })

        val picked = update.update(opened, AiRecipeEvent.Ui.OwnDishPicked(own.id))
        val saved = assertIs<AiRecipeCommand.SaveDraft>(picked.commands.single())
        assertEquals(setOf(own.id), saved.draft?.ownDishIds)
        val added = requireNotNull(picked.state)
        assertNull(plan(added).picker)
        assertEquals(MealType.BREAKFAST, plan(added).days[1].last().mealType)

        val replaced = added.on(AiRecipeEvent.Ui.PlanDayRegenerateClicked(1))
            .on(AiRecipeEvent.Internal.DayRegenerated(1, listOf(dish("Рагу")), isTemplate = false))
        assertEquals(listOf("Рагу", "Мой омлет"), plan(replaced).days[1].map { it.title })

        val again = replaced.on(AiRecipeEvent.Ui.RegenerateClicked).on(
            AiRecipeEvent.Internal.PlanGenerated(listOf(listOf(dish("Плов")), listOf(dish("Уха")))),
        )
        assertEquals(listOf(listOf("Плов"), listOf("Уха", "Мой омлет")), plan(again).days.map { day -> day.map { it.title } })
        assertEquals(setOf(own.id), plan(again).ownDishIds)
    }

    @Test
    fun `unfinished menu returns after reopening until a new one is asked`() = runTest {
        val drafts = FakeMenuDraftStore()
        val diary = FakeDiaryRepository()
        val dispatchers = TestCoroutineDispatchers()
        val catalog = FakeCatalogRepository()
        val handler = AiRecipeCommandsFlowHandler(
            GenerateBudgetMenuUseCase(FakeRecipeRepository(), catalog, dispatchers),
            catalog,
            LogRecipeToDiaryUseCase(diary, dispatchers),
            userIdProvider = { UserId("me") },
            timeZone = TimeZone.UTC,
            drafts = drafts,
        )
        suspend fun run(command: AiRecipeCommand) = handler.handle(flowOf(command)).toList()
        val removed = update.update(
            result(listOf(dish("Каша"), dish("Суп")), listOf(dish("Рагу"))).copy(
                prompt = start.prompt.copy(query = "без свинины", planDates = listOf(monday, tuesday)),
            ),
            AiRecipeEvent.Ui.PlanMealRemoved(0, 0),
        )
        run(removed.commands.single())

        assertEquals(AiRecipeCommand.LoadDraft, update.update(start, AiRecipeEvent.Ui.Opened).commands.single())
        val loaded = run(AiRecipeCommand.LoadDraft).single()
        val restored = start.on(loaded)

        assertEquals(listOf("Суп", "Рагу"), plan(restored).days.flatten().map { it.title })
        assertEquals(listOf(monday, tuesday), plan(restored).dates)
        assertEquals("без свинины", restored.prompt.query)
        val fresh = update.update(restored, AiRecipeEvent.Ui.NewMenuClicked)
        assertEquals(AiRecipeState.Content.Configuring, fresh.state?.content)
        run(fresh.commands.single())
        assertTrue(run(AiRecipeCommand.LoadDraft).isEmpty())

        // Добавленное в дневник меню черновиком больше не остаётся.
        run(removed.commands.single())
        run(AiRecipeCommand.AddPlanToDiary(listOf(PlannedDay(monday, listOf(dish("Суп"))))))
        assertNull(drafts.load(UserId("me")))
    }

    private class FakeMenuDraftStore : MenuDraftStore {
        private val stored = mutableMapOf<UserId, MenuDraft>()
        override suspend fun load(userId: UserId): MenuDraft? = stored[userId]
        override suspend fun save(userId: UserId, draft: MenuDraft) {
            stored[userId] = draft
        }

        override suspend fun clear(userId: UserId) {
            stored.remove(userId)
        }
    }

    @Test
    fun `regeneration asks for one day only`() = runTest {
        val recipes = FakeRecipeRepository().apply {
            planToReturn = MealPlan("plan", TargetPeriod.DAY, listOf(dish("Рагу")), NutritionFacts.ZERO, Money.ZERO)
        }
        val dispatchers = TestCoroutineDispatchers()
        val catalog = FakeCatalogRepository()
        val handler = AiRecipeCommandsFlowHandler(
            GenerateBudgetMenuUseCase(recipes, catalog, dispatchers),
            catalog,
            LogRecipeToDiaryUseCase(FakeDiaryRepository(), dispatchers),
        )
        val prompt = start.prompt.copy(planDates = listOf(monday, tuesday))

        val event = handler
            .handle(flowOf<AiRecipeCommand>(AiRecipeCommand.RegenerateDay(prompt, 1, listOf("Суп"))))
            .toList()
            .single()

        assertEquals(1, assertIs<AiRecipeEvent.Internal.DayRegenerated>(event).day)
        assertEquals(1, recipes.generateCallCount)
        assertTrue("день 2 из 2" in recipes.requestedParams.single().userNote)
    }
}
