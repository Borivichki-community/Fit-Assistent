package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.AccessMode
import dev.andre.nutritionist.domain.model.ContentVisibility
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
import dev.andre.nutritionist.domain.model.withItem
import dev.andre.nutritionist.domain.usecase.ApplyMealPlanDayToDiaryUseCase
import dev.andre.nutritionist.domain.usecase.LogRecipeToDiaryUseCase
import dev.andre.nutritionist.fake.FakeCoachingRepository
import dev.andre.nutritionist.fake.FakeDiaryRepository
import dev.andre.nutritionist.fake.FakeMealPlanRepository
import dev.andre.nutritionist.fake.FakeRecipeCatalogRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class MealPlansFlowTest {

    @Test
    fun `update restricts non-coach from PAID mode and builds CreatePlan command`() {
        val update = MealPlansUpdate()
        val clientState = MealPlansState(currentUserId = UserId("u1"), isCoach = false)
        val afterPaidAttempt = requireNotNull(
            update.update(clientState, MealPlansEvent.Ui.AccessModeSelected(AccessMode.PAID)).state,
        )
        assertEquals(AccessMode.FREE, afterPaidAttempt.accessMode)

        val coachState = MealPlansState(
            currentUserId = UserId("coach-1"),
            isCoach = true,
            titleInput = "Сушка 7 дней",
            durationDays = 7,
            accessMode = AccessMode.PAID,
            priceRubInput = "1200",
        )
        val cmd = assertIs<MealPlansCommand.CreatePlan>(
            update.update(coachState, MealPlansEvent.Ui.CreatePlanClicked).commands.single(),
        )
        assertEquals(7, cmd.durationDays)
        assertEquals(120_000L, cmd.priceMinor)
        assertEquals(AccessMode.PAID, cmd.accessMode)
    }

    @Test
    fun `without network saved own and public plans are shown`() = runTest {
        val dispatchers = TestCoroutineDispatchers()
        val me = UserId("me")
        val own = MealPlanTemplate(MealPlanTemplateId("own"), me, title = "Мой план", durationDays = 1)
        val shared = own.copy(
            id = MealPlanTemplateId("shared"),
            authorId = UserId("coach"),
            title = "Общий план",
            visibility = ContentVisibility.PUBLIC,
        )
        // Чужой личный план остался от другой учётной записи на этом устройстве.
        val foreign = shared.copy(id = MealPlanTemplateId("foreign"), visibility = ContentVisibility.PRIVATE)
        val planRepo = FakeMealPlanRepository().apply {
            errorToThrow = DomainError.NetworkUnavailable("offline")
            cachedPlans.addAll(listOf(own, shared, foreign))
        }
        val diaryRepo = FakeDiaryRepository()
        val handler = MealPlansCommandsFlowHandler(
            mealPlanRepository = planRepo,
            recipeCatalogRepository = FakeRecipeCatalogRepository(),
            coachingRepository = FakeCoachingRepository(),
            logRecipeToDiaryUseCase = LogRecipeToDiaryUseCase(diaryRepo, dispatchers),
            applyMealPlanDayToDiaryUseCase = ApplyMealPlanDayToDiaryUseCase(diaryRepo, dispatchers),
            dispatchers = dispatchers,
        )

        val events = handler.handle(flowOf(MealPlansCommand.LoadAll(me, "", null))).toList()

        // Сохранённое показано сразу, до ответа сервера.
        val first = assertIs<MealPlansEvent.Internal.DataLoaded>(events.first())
        assertEquals(listOf(own, shared), first.snapshot.plans)
        assertFalse(first.snapshot.isFromCache)
        val loaded = assertIs<MealPlansEvent.Internal.DataLoaded>(events.last())
        assertEquals(listOf(own, shared), loaded.snapshot.plans)
        assertTrue(loaded.snapshot.isFromCache)
        val next = MealPlansUpdate().update(MealPlansState(currentUserId = me), loaded)
        assertTrue(next.news.any { it is MealPlansNews.ShowSnackbar })

        // Когда сохранять нечего, это пустой список с возможностью создать план, а не ошибка.
        planRepo.cachedPlans.clear()
        val coachOnly = MealPlansCommand.LoadAll(me, "", null, clientPlansOnly = true)
        val empty = assertIs<MealPlansEvent.Internal.DataLoaded>(handler.handle(flowOf(coachOnly)).toList().single())
        assertTrue(empty.snapshot.plans.isEmpty())
        assertTrue(empty.snapshot.isFromCache)
        val shown = MealPlansUpdate().update(MealPlansState(currentUserId = me, clientPlansOnly = true), empty)
        assertEquals(MealPlansState.Content.Loaded, shown.state?.content)
    }

    @Test
    fun `a link to a plan that cannot be opened is reported`() = runTest {
        val dispatchers = TestCoroutineDispatchers()
        val me = UserId("me")
        val diaryRepo = FakeDiaryRepository()
        val handler = MealPlansCommandsFlowHandler(
            mealPlanRepository = FakeMealPlanRepository(),
            recipeCatalogRepository = FakeRecipeCatalogRepository(),
            coachingRepository = FakeCoachingRepository(),
            logRecipeToDiaryUseCase = LogRecipeToDiaryUseCase(diaryRepo, dispatchers),
            applyMealPlanDayToDiaryUseCase = ApplyMealPlanDayToDiaryUseCase(diaryRepo, dispatchers),
            dispatchers = dispatchers,
        )
        val command = MealPlansCommand.LoadAll(me, "", MealPlanTemplateId("closed-plan"))

        val loaded = assertIs<MealPlansEvent.Internal.DataLoaded>(handler.handle(flowOf(command)).toList().single())

        assertTrue(loaded.snapshot.isInitialPlanMissing)
        val next = MealPlansUpdate().update(MealPlansState(currentUserId = me), loaded)
        assertTrue(next.news.any { it is MealPlansNews.ShowSnackbar })
    }

    @Test
    fun `handler creates publishes subscribes and logs recipe or plan day to diary`() = runTest {
        val dispatchers = TestCoroutineDispatchers()
        val planRepo = FakeMealPlanRepository()
        val recipeRepo = FakeRecipeCatalogRepository()
        val coachingRepo = FakeCoachingRepository()
        val diaryRepo = FakeDiaryRepository()
        val starterRecipe = Recipe(
            id = RecipeId("r-1"),
            title = "Курица с гречкой",
            totalWeightGrams = 300.0,
            nutrition = NutritionFacts(150.0, 18.0, 4.0, 12.0),
            mealType = MealType.LUNCH,
            estimatedCost = Money.fromMinor(21_000L),
        )
        recipeRepo.saveRecipe(starterRecipe)

        val handler = MealPlansCommandsFlowHandler(
            mealPlanRepository = planRepo,
            recipeCatalogRepository = recipeRepo,
            coachingRepository = coachingRepo,
            logRecipeToDiaryUseCase = LogRecipeToDiaryUseCase(diaryRepo, dispatchers),
            applyMealPlanDayToDiaryUseCase = ApplyMealPlanDayToDiaryUseCase(diaryRepo, dispatchers),
            dispatchers = dispatchers,
        )

        val created = assertIs<MealPlansEvent.Internal.PlanSaved>(
            handler.handle(
                flowOf(
                    MealPlansCommand.CreatePlan(
                        authorId = UserId("coach-1"),
                        isCoach = true,
                        title = "Неделя ПП",
                        description = "Описание",
                        durationDays = 7,
                        accessMode = AccessMode.FREE,
                        priceMinor = 0L,
                        visibility = ContentVisibility.PRIVATE,
                    ),
                ),
            ).toList().single(),
        ).plan

        assertEquals(emptyList(), created.days, "Новый план не должен получать блюда сам")
        val dish = MealPlanItem(
            id = MealPlanItemId("item-1"),
            planId = created.id,
            dayNumber = 1,
            mealSlot = MealType.LUNCH,
            itemType = PlanItemType.RECIPE,
            itemId = starterRecipe.id.raw,
            nameSnapshot = starterRecipe.title,
            weightGrams = 300.0,
            nutrition = starterRecipe.nutrition * 3.0,
            estimatedCost = starterRecipe.estimatedCost,
        )

        val published = assertIs<MealPlansEvent.Internal.PlanSaved>(
            handler.handle(
                flowOf(
                    MealPlansCommand.UpdatePlan(
                        created.withItem(dish).copy(visibility = ContentVisibility.PUBLIC),
                        "Опубликовано",
                    ),
                ),
            ).toList().single(),
        ).plan
        assertEquals(ContentVisibility.PUBLIC, published.visibility)

        val subscribed = assertIs<MealPlansEvent.Internal.ActionSucceeded>(
            handler.handle(flowOf(MealPlansCommand.SubscribeToPlan(UserId("student-1"), published.id))).toList().single(),
        )
        assertEquals(1, coachingRepo.grants.size)
        assertEquals("Подписка на меню оформлена", subscribed.message)

        val applied = assertIs<MealPlansEvent.Internal.ActionSucceeded>(
            handler.handle(
                flowOf(MealPlansCommand.ApplyPlanToDates(published, listOf(LocalDate(2026, 12, 1)))),
            ).toList().single(),
        )
        assertEquals("В дневник добавлено блюд: 1, дней: 1", applied.message)
        assertEquals(1, diaryRepo.addedRecords.size)
    }
}
