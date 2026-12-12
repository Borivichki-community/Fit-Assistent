package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.AccessMode
import dev.andre.nutritionist.domain.model.MealPlanDay
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PlanItemType
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.findItem
import dev.andre.nutritionist.domain.model.itemsOfDay
import dev.andre.nutritionist.domain.usecase.ApplyMealPlanDayToDiaryUseCase
import dev.andre.nutritionist.domain.usecase.LogRecipeToDiaryUseCase
import dev.andre.nutritionist.fake.FakeCoachingRepository
import dev.andre.nutritionist.fake.FakeDiaryRepository
import dev.andre.nutritionist.fake.FakeMealPlanRepository
import dev.andre.nutritionist.fake.FakeRecipeCatalogRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import dev.andre.nutritionist.presentation.catalog.CatalogTab
import dev.andre.nutritionist.domain.model.scheduleFrom
import kotlinx.datetime.LocalDate
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.copyFor

class MealPlansScreenLogicTest {

    private val owner = UserId("owner")
    private val planId = MealPlanTemplateId("plan")
    private val update = MealPlansUpdate()
    private val mapper = MealPlansUiStateMapper()

    private val porridge = item("porridge", MealType.BREAKFAST, weight = 200.0, calories = 320.0)
    private val chicken = item("chicken", MealType.LUNCH, weight = 300.0, calories = 480.0)

    private val plan = MealPlanTemplate(
        id = planId,
        authorId = owner,
        title = "Сушка 2400",
        description = "снижение жировой массы",
        durationDays = 2,
        days = listOf(MealPlanDay(1, listOf(porridge, chicken))),
    )

    private val state = MealPlansState(
        currentUserId = owner,
        plans = listOf(plan),
        selectedPlanId = planId,
        activePlanIds = listOf(planId),
        itemExtras = mapOf(
            porridge.id to PlanItemExtras(cost = Money.fromMinor(18_000), portionWeightGrams = 200.0),
            chicken.id to PlanItemExtras(portionWeightGrams = 300.0),
        ),
        targets = PlanTargets(calories = 2000, dailyBudget = Money.fromMinor(180_000)),
        content = MealPlansState.Content.Loaded,
    )

    @Test
    fun workoutTabShowsOnlyWorkoutPlansAndCreatesThem() {
        val workoutId = MealPlanTemplateId("workout")
        val workout = plan.copy(id = workoutId, title = "Силовая", kind = dev.andre.nutritionist.domain.model.PlanKind.WORKOUT, days = emptyList())
        val both = state.copy(plans = listOf(plan, workout))

        val meals = assertIs<MealPlansUiState.Content.Success>(mapper.map(both).content)
        assertEquals(listOf(planId), meals.tabs.map { it.id })

        val switched = update.update(both, MealPlansEvent.Ui.KindSelected(dev.andre.nutritionist.domain.model.PlanKind.WORKOUT))
        val workouts = requireNotNull(switched.state)
        assertEquals(workoutId, workouts.selectedPlanId)
        val ui = assertIs<MealPlansUiState.Content.Success>(mapper.map(workouts).content)
        assertEquals(listOf(workoutId), ui.tabs.map { it.id })
        // В плане упражнений нет приёмов пищи — только раздел «Тренировка».
        assertTrue(requireNotNull(ui.plan).sections.isEmpty())

        val created = update.update(workouts.copy(titleInput = "Ноги"), MealPlansEvent.Ui.CreatePlanClicked)
        assertEquals(
            dev.andre.nutritionist.domain.model.PlanKind.WORKOUT,
            (created.commands.single() as MealPlansCommand.CreatePlan).kind,
        )
    }

    @Test
    fun workoutPlanAddedFromSearchOpensOnTheWorkoutTab() {
        val foreign = plan.copy(
            id = MealPlanTemplateId("foreign"),
            authorId = UserId("coach"),
            title = "Силовая база",
            visibility = ContentVisibility.PUBLIC,
            kind = dev.andre.nutritionist.domain.model.PlanKind.WORKOUT,
        )
        val searching = state.copy(plans = listOf(plan, foreign), isSearchOpen = true)

        val opened = requireNotNull(update.update(searching, MealPlansEvent.Ui.PlanSelected(foreign.id)).state)
        assertEquals(dev.andre.nutritionist.domain.model.PlanKind.WORKOUT, opened.kind)

        val copying = update.update(searching, MealPlansEvent.Ui.CopyPlanClicked(foreign.id))
        assertIs<MealPlansCommand.CopyPlan>(copying.commands.first())
        val copy = foreign.copyFor(owner, RecipeAuthorType.USER, MealPlanTemplateId("copy"))
        val saved = requireNotNull(
            update.update(requireNotNull(copying.state), MealPlansEvent.Internal.PlanSaved(plan = copy, message = "Добавлено")).state,
        )
        assertEquals(dev.andre.nutritionist.domain.model.PlanKind.WORKOUT to copy.id, saved.kind to saved.selectedPlanId)
        val ui = assertIs<MealPlansUiState.Content.Success>(mapper.map(saved).content)
        assertTrue(copy.id in ui.tabs.map { it.id })
    }

    @Test
    fun mapperBuildsHeaderSummaryAndMealSections() {
        val success = assertIs<MealPlansUiState.Content.Success>(mapper.map(state).content)

        assertEquals("Цель: снижение жировой массы", success.header.subtitle)
        assertTrue(success.header.isActive)
        assertEquals(listOf("СУШКА 2400"), success.tabs.map { it.title })
        val selected = requireNotNull(success.plan)
        assertEquals("из 2 000 ккал", selected.summary.caloriesTargetLabel)
        // У курицы цена неизвестна, поэтому сумма помечена как неполная.
        assertEquals("≈ 180 ₽", selected.summary.totalCostLabel)
        assertEquals("Бюджет: ~1 800 ₽", selected.summary.budgetLabel)
        assertEquals(MealType.entries.toList(), selected.sections.map { it.section.type })
        assertEquals("1 блюдо", selected.sections.first().countLabel)
        assertEquals("16% от суточной нормы", selected.sections.first().section.entries.single().dailyBalanceShareLabel)
        assertNull(selected.sections.last().countLabel)
        assertEquals(listOf("День 1", "День 2"), selected.days.map { it.label })
    }

    @Test
    fun slotsAreNamedAsInDiaryAndShowTotalsOnlyWhenExpanded() {
        val expanded = requireNotNull(assertIs<MealPlansUiState.Content.Success>(mapper.map(state).content).plan)
        val collapsedState = state.copy(collapsedSlots = setOf(MealType.BREAKFAST))
        val collapsed = requireNotNull(assertIs<MealPlansUiState.Content.Success>(mapper.map(collapsedState).content).plan)

        assertEquals(
            listOf("Утренний слот", "Дневной приём", "Вечерний приём", "Перекус & Другое"),
            expanded.sections.map { it.section.title },
        )
        val summary = requireNotNull(expanded.sections.first().section.summaryLabel)
        assertTrue("320" in summary && "Б " in summary && "180 ₽" in summary, summary)
        // У пустого и у свёрнутого слота суммы не видно.
        assertNull(expanded.sections.last().section.summaryLabel)
        assertNull(collapsed.sections.first().section.summaryLabel)
        assertEquals("Утренний слот", collapsed.sections.first().section.title)
    }

    @Test
    fun lightningShowsPlanInDiaryAndSecondPressRemovesIt() {
        val inactive = state.copy(activePlanIds = emptyList())
        val activate = update.update(inactive, MealPlansEvent.Ui.SetActiveClicked(planId))
        val deactivate = update.update(state, MealPlansEvent.Ui.SetActiveClicked(planId))

        assertEquals(MealPlansCommand.SetPlanShown(planId, isShown = true), activate.commands.single())
        assertEquals(MealPlansCommand.SetPlanShown(planId, isShown = false), deactivate.commands.single())
        val summary = requireNotNull(assertIs<MealPlansUiState.Content.Success>(mapper.map(state).content).plan).summary
        assertTrue(summary.canActivate && summary.isActive)
    }

    @Test
    fun repeatedTapsRunRecipeActionOnceUntilItIsFinished() {
        val recipeId = RecipeId("recipe")
        val tap = MealPlansEvent.Ui.ForkRecipeClicked(recipeId)
        val first = update.update(state, tap)
        val busy = requireNotNull(first.state)

        assertEquals(MealPlansCommand.ForkRecipe(recipeId), first.commands.single())
        assertTrue(update.update(busy, tap).commands.isEmpty())
        assertTrue(update.update(busy, MealPlansEvent.Ui.PublishRecipeClicked(recipeId)).commands.isEmpty())

        val done = requireNotNull(update.update(busy, MealPlansEvent.Internal.ActionSucceeded("Готово")).state)
        assertEquals(MealPlansCommand.ForkRecipe(recipeId), update.update(done, tap).commands.single())
    }

    @Test
    fun unsavedRemovalIsRolledBackWithoutNetwork() {
        val removed = requireNotNull(update.update(state, MealPlansEvent.Ui.ItemRemoveClicked(porridge.id)).state)
        val failed = update.update(
            removed,
            MealPlansEvent.Internal.ActionFailed(DomainError.NetworkUnavailable("offline")),
        )
        val restored = requireNotNull(failed.state)

        assertEquals(porridge, restored.selectedPlan?.findItem(porridge.id))
        assertNull(restored.removedItem)
        assertEquals(
            MealPlansNews.ShowSnackbar("Нет сети: изменение не сохранено"),
            failed.news.single(),
        )
    }

    @Test
    fun slotPlusOpensSharedWindowAndLeadsToCatalogOrGenerator() {
        val day2 = state.copy(selectedDay = 2)
        val opened = requireNotNull(update.update(day2, MealPlansEvent.Ui.SlotAddClicked(MealType.DINNER)).state)
        val sheet = assertIs<PlanSheetUiModel.AddOptions>(mapper.map(opened).sheet)
        assertEquals("Вечерний приём", sheet.title)

        val toCatalog = update.update(opened, MealPlansEvent.Ui.AddFromCatalogClicked(CatalogTab.FAVORITES))
        val placement = MealPlanPlacement(setOf(planId), MealType.DINNER, dayNumber = 2)
        assertEquals(MealPlansNews.NavigateToCatalog(placement, CatalogTab.FAVORITES), toCatalog.news.single())
        assertNull(toCatalog.state?.sheet)

        val toAi = update.update(opened, MealPlansEvent.Ui.AddWithAiClicked)
        assertEquals(MealPlansNews.NavigateToAiGenerator(placement, 600), toAi.news.single())
    }

    @Test
    fun coachPlansUseTheSameWindowAndGeneratorAndRefreshWaitsForFirstLoad() {
        val workspace = state.copy(clientPlansOnly = true)
        val opened = update.update(workspace, MealPlansEvent.Ui.SlotAddClicked(MealType.LUNCH)).state
        assertEquals(MealPlansSheet.AddOptions(MealType.LUNCH), opened?.sheet)
        assertIs<MealPlansNews.NavigateToPlanGenerator>(
            update.update(workspace, MealPlansEvent.Ui.GenerateDaysClicked).news.single(),
        )

        assertIs<MealPlansCommand.LoadAll>(update.update(state, MealPlansEvent.Ui.Refresh).commands.single())
        val loading = state.copy(content = MealPlansState.Content.Loading)
        assertTrue(update.update(loading, MealPlansEvent.Ui.Refresh).commands.isEmpty())
    }

    @Test
    fun multiDayPlanTakesOneStartDateAndRunsConsecutiveDays() {
        val opened = requireNotNull(update.update(state, MealPlansEvent.Ui.ApplyToDatesClicked(planId)).state)
        val monday = LocalDate(2026, 12, 7)
        val friday = LocalDate(2026, 12, 11)
        val first = requireNotNull(update.update(opened, MealPlansEvent.Ui.ApplyDateToggled(monday)).state)
        val moved = requireNotNull(update.update(first, MealPlansEvent.Ui.ApplyDateToggled(friday)).state)

        val sheet = assertIs<PlanSheetUiModel.ApplyDates>(MealPlansUiStateMapper { monday }.map(moved).sheet)
        assertEquals(listOf(friday), sheet.days.filter { it.isSelected }.map { it.date })
        assertTrue("по 12 декабря" in sheet.hint, sheet.hint)
        val confirmed = update.update(moved, MealPlansEvent.Ui.ApplyDatesConfirmed)
        assertEquals(MealPlansCommand.ApplyPlanToDates(plan, listOf(friday)), confirmed.commands.single())

        val secondDay = MealPlanDay(2, listOf(porridge.copy(dayNumber = 2)))
        val schedule = plan.copy(days = plan.days + secondDay).scheduleFrom(listOf(monday))
        assertEquals(listOf(monday, LocalDate(2026, 12, 8)), schedule.map { it.first })
    }

    @Test
    fun singleDayPlanCanBeAppliedToSeveralDates() {
        val single = state.copy(plans = listOf(plan.copy(durationDays = 1)))
        val dates = listOf(LocalDate(2026, 12, 7), LocalDate(2026, 12, 9))
        val chosen = dates.fold(
            requireNotNull(update.update(single, MealPlansEvent.Ui.ApplyToDatesClicked(planId)).state),
        ) { current, date ->
            requireNotNull(update.update(current, MealPlansEvent.Ui.ApplyDateToggled(date)).state)
        }

        val command = update.update(chosen, MealPlansEvent.Ui.ApplyDatesConfirmed).commands.single()
        assertEquals(dates, assertIs<MealPlansCommand.ApplyPlanToDates>(command).dates)
    }

    @Test
    fun searchOpensFromHeaderAndOffersCopyOnlyForFreePublicPlans() {
        val free = plan.copy(id = MealPlanTemplateId("free"), authorId = UserId("coach"), title = "Открытый",
            visibility = ContentVisibility.PUBLIC)
        val paid = free.copy(id = MealPlanTemplateId("paid"), title = "Открытый платный", accessMode = AccessMode.PAID)
        val loaded = state.copy(plans = listOf(plan, free, paid))
        val opened = requireNotNull(update.update(loaded, MealPlansEvent.Ui.SearchToggled).state)
        val typed = requireNotNull(update.update(opened, MealPlansEvent.Ui.SearchQueryChanged("открыт")).state)

        val success = assertIs<MealPlansUiState.Content.Success>(mapper.map(typed).content)
        assertTrue(success.isSearchOpen)
        assertEquals(listOf(free.id, paid.id), success.community.map { it.id })
        assertEquals(listOf(true, false), success.community.map { it.canCopy })
        assertEquals(listOf(false, true), success.community.map { it.canSubscribe })

        val copy = update.update(typed, MealPlansEvent.Ui.CopyPlanClicked(free.id))
        assertEquals(MealPlansCommand.CopyPlan(owner, false, free.id), copy.commands.first())
        assertEquals(false, copy.state?.isSearchOpen)
        assertTrue(update.update(typed, MealPlansEvent.Ui.CopyPlanClicked(paid.id)).commands.isEmpty())

        val mine = free.copyFor(owner, RecipeAuthorType.USER, MealPlanTemplateId("mine"))
        assertEquals(owner, mine.authorId)
        assertEquals(ContentVisibility.PRIVATE, mine.visibility)
        assertTrue(mine.days.flatMap { it.items }.all { it.planId == mine.id && it.id != porridge.id })
    }

    @Test
    fun coachWorkspaceKeepsOnlyOwnClientPlansAndCreatesAssignedPlans() {
        val assigned = plan.copy(id = MealPlanTemplateId("assigned"), accessMode = AccessMode.COACH_ASSIGNED)
        val foreign = assigned.copy(id = MealPlanTemplateId("foreign"), authorId = UserId("another-coach"))
        val workspace = state.copy(isCoach = true, clientPlansOnly = true)
        val loaded = requireNotNull(
            update.update(
                workspace,
                MealPlansEvent.Internal.DataLoaded(MealPlansSnapshot(listOf(plan, assigned), emptyList(), foreign)),
            ).state,
        )

        assertEquals(listOf(assigned), loaded.plans)
        assertEquals(assigned.id, loaded.selectedPlanId)
        val menu = requireNotNull(update.update(loaded, MealPlansEvent.Ui.MenuClicked).state)
        assertEquals(false, assertIs<PlanSheetUiModel.Menu>(mapper.map(menu).sheet).canSetActive)
        assertTrue(update.update(menu, MealPlansEvent.Ui.SetActiveClicked(assigned.id)).commands.isEmpty())
        assertNull(update.update(loaded, MealPlansEvent.Internal.PlanDetailsLoaded(foreign, emptyMap())).state)

        val creating = requireNotNull(update.update(loaded, MealPlansEvent.Ui.NewPlanClicked).state)
        assertEquals(AccessMode.COACH_ASSIGNED, creating.accessMode)
        assertEquals(
            AccessMode.COACH_ASSIGNED,
            update.update(creating, MealPlansEvent.Ui.AccessModeSelected(AccessMode.PAID)).state?.accessMode,
        )
    }

    @Test
    fun foreignPlanIsReadOnly() {
        val foreign = state.copy(currentUserId = UserId("guest"))

        val success = assertIs<MealPlansUiState.Content.Success>(mapper.map(foreign).content)

        assertEquals(false, success.header.canEdit)
        assertEquals(false, success.plan?.summary?.canAddDish)
        assertTrue(update.update(foreign, MealPlansEvent.Ui.ItemRemoveClicked(porridge.id)).commands.isEmpty())
    }

    @Test
    fun removedDishCanBeRestored() {
        val removal = update.update(state, MealPlansEvent.Ui.ItemRemoveClicked(porridge.id))
        val removed = requireNotNull(removal.state)

        assertNull(removed.selectedPlan?.findItem(porridge.id))
        assertIs<MealPlansNews.ShowUndoRemove>(removal.news.single())
        assertIs<MealPlansCommand.UpdatePlan>(removal.commands.single())

        val saved = requireNotNull(
            update.update(removed, MealPlansEvent.Internal.PlanSaved(requireNotNull(removed.selectedPlan))).state,
        )
        val restore = update.update(saved, MealPlansEvent.Ui.UndoRemoveClicked)

        assertEquals(porridge, restore.state?.selectedPlan?.findItem(porridge.id))
        assertIs<MealPlansCommand.UpdatePlan>(restore.commands.single())
    }

    @Test
    fun portionScalingRecalculatesNutritionAndStopsAtHalfPortion() {
        val half = update.update(state, MealPlansEvent.Ui.ItemScaled(porridge.id, -0.5))
        val scaled = requireNotNull(half.state?.selectedPlan?.findItem(porridge.id))

        assertEquals(100.0, scaled.weightGrams)
        assertEquals(160.0, scaled.nutrition.calories)
        assertEquals(Money.fromMinor(9_000), half.state?.itemExtras?.get(porridge.id)?.cost)

        val idle = requireNotNull(half.state).copy(isSubmitting = false)
        assertTrue(update.update(idle, MealPlansEvent.Ui.ItemScaled(porridge.id, -0.5)).commands.isEmpty())
    }

    @Test
    fun deletingPlanRequiresConfirmation() {
        val asked = requireNotNull(update.update(state, MealPlansEvent.Ui.DeleteClicked(planId)).state)
        assertEquals(MealPlansSheet.ConfirmDelete(planId), asked.sheet)

        val confirmed = update.update(asked, MealPlansEvent.Ui.DeleteConfirmed)

        assertEquals(MealPlansCommand.DeletePlan(planId), confirmed.commands.single())
    }

    @Test
    fun loadedDataPrefersActivePlanAndRequestsItsDetails() {
        val other = plan.copy(id = MealPlanTemplateId("other"))

        val next = update.update(
            MealPlansState(currentUserId = owner),
            MealPlansEvent.Internal.DataLoaded(
                MealPlansSnapshot(plans = listOf(plan, other), recipes = emptyList(), activePlanIds = listOf(other.id)),
            ),
        )

        assertEquals(other.id, next.state?.selectedPlanId)
        assertEquals(MealPlansCommand.LoadPlanDetails(other.id), next.commands.single())
    }

    @Test
    fun pickedRecipeIsAddedToSelectedDayAndSlot() = runTest {
        val plans = FakeMealPlanRepository().apply { plans.add(plan) }
        val recipes = FakeRecipeCatalogRepository()
        val soup = Recipe(
            id = RecipeId("soup"),
            title = "Суп",
            totalWeightGrams = 600.0,
            servingsCount = 2,
            nutrition = NutritionFacts(calories = 50.0),
            estimatedCost = Money.fromMinor(30_000),
        )
        recipes.saveRecipe(soup)
        val dispatchers = TestCoroutineDispatchers()
        val handler = MealPlansCommandsFlowHandler(
            mealPlanRepository = plans,
            recipeCatalogRepository = recipes,
            coachingRepository = FakeCoachingRepository(),
            logRecipeToDiaryUseCase = LogRecipeToDiaryUseCase(FakeDiaryRepository(), dispatchers),
            applyMealPlanDayToDiaryUseCase = ApplyMealPlanDayToDiaryUseCase(FakeDiaryRepository(), dispatchers),
            dispatchers = dispatchers,
        )

        val events = handler.handle(
            flowOf(MealPlansCommand.AddDish(owner, planId, 2, MealType.DINNER, soup)),
        ).toList()
        // План приходит сразу, цены и порции — следом.
        assertIs<MealPlansEvent.Internal.ExtrasLoaded>(events.last())
        val event = events.first()

        val saved = assertIs<MealPlansEvent.Internal.PlanSaved>(event).plan
        val added = saved.itemsOfDay(2).single()
        assertEquals(MealType.DINNER, added.mealSlot)
        assertEquals(300.0, added.weightGrams)
        assertEquals(150.0, added.nutrition.calories)
        assertEquals(2, saved.itemsOfDay(1).size)
    }

    private fun item(id: String, slot: MealType, weight: Double, calories: Double) = MealPlanItem(
        id = MealPlanItemId(id),
        planId = MealPlanTemplateId("plan"),
        dayNumber = 1,
        mealSlot = slot,
        itemType = PlanItemType.RECIPE,
        itemId = "recipe-$id",
        nameSnapshot = id,
        weightGrams = weight,
        nutrition = NutritionFacts(calories = calories, proteins = 20.0, fats = 10.0, carbs = 30.0),
    )
}
