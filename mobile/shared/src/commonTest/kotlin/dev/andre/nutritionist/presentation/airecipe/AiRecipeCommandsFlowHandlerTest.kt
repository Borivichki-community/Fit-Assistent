package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.model.*
import kotlin.test.*
import dev.andre.nutritionist.fake.*
import dev.andre.nutritionist.domain.usecase.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import dev.andre.nutritionist.domain.auth.UserIdProvider

class AiRecipeCommandsFlowHandlerTest {
    @Test
    fun `recipe generated for a plan is saved and placed into the chosen slot`() = runTest {
        val dispatchers = TestCoroutineDispatchers()
        val me = UserId("me")
        val planId = MealPlanTemplateId("plan")
        val plans = FakeMealPlanRepository().apply {
            plans.add(MealPlanTemplate(planId, me, title = "Неделя", durationDays = 3))
        }
        val saved = FakeRecipeCatalogRepository()
        val handler = AiRecipeCommandsFlowHandler(
            GenerateBudgetMenuUseCase(FakeRecipeRepository(), FakeCatalogRepository(), dispatchers),
            FakeCatalogRepository(),
            LogRecipeToDiaryUseCase(FakeDiaryRepository(), dispatchers),
            userIdProvider = object : UserIdProvider {
                override fun getUserId(): UserId = me
            },
            recipeCatalog = saved,
            mealPlans = plans,
        )
        val recipe = Recipe(
            id = RecipeId("generated"),
            title = "Омлет",
            totalWeightGrams = 200.0,
            nutrition = NutritionFacts(150.0, 10.0, 11.0, 2.0),
        )
        val placement = MealPlanPlacement(setOf(planId), MealType.DINNER, dayNumber = 2)

        val event = handler.handle(flowOf(AiRecipeCommand.AddRecipeToPlan(recipe, placement))).toList().single()

        assertEquals(AiRecipeEvent.Internal.RecipeAddedToPlan, event)
        val item = plans.plans.single().days.single { it.dayNumber == 2 }.items.single()
        assertEquals(MealType.DINNER, item.mealSlot)
        assertEquals(300.0, item.nutrition.calories)
    }

    @Test
    fun weeklyPlanGeneratesSevenDays() = runTest {
        val dispatchers = TestCoroutineDispatchers()
        val dish = Recipe(RecipeId("dish"), "Овощи", nutrition = NutritionFacts.ZERO)
        val recipes = FakeRecipeRepository().apply {
            planToReturn = MealPlan("plan", TargetPeriod.DAY, listOf(dish), NutritionFacts.ZERO, Money.ZERO)
        }
        val catalog = FakeCatalogRepository()
        val handler = AiRecipeCommandsFlowHandler(
            GenerateBudgetMenuUseCase(recipes, catalog, dispatchers),
            catalog, LogRecipeToDiaryUseCase(FakeDiaryRepository(), dispatchers),
        )
        val prompt = AiRecipePrompt(MealType.LUNCH, 2_000, query = "Без лактозы", planPeriod = AiPlanPeriod.WEEK)

        val events = handler.handle(flowOf(AiRecipeCommand.Generate(prompt))).toList()
        val plan = assertIs<AiRecipeEvent.Internal.PlanGenerated>(events.last())
        assertEquals(7, plan.days.size)
        assertEquals(7, recipes.generateCallCount)
    }

    @Test
    fun regenerationSendsShownTitlesAndRetriesUntilTheDishIsNew() = runTest {
        val dispatchers = TestCoroutineDispatchers()
        fun planOf(title: String) = MealPlan(
            title, TargetPeriod.DINNER,
            listOf(Recipe(RecipeId(title), title, nutrition = NutritionFacts.ZERO)),
            NutritionFacts.ZERO, Money.ZERO,
        )
        val recipes = FakeRecipeRepository().apply { plansToReturn = listOf(planOf("Каша"), planOf("Омлет")) }
        val catalog = FakeCatalogRepository()
        val handler = AiRecipeCommandsFlowHandler(
            GenerateBudgetMenuUseCase(recipes, catalog, dispatchers),
            catalog, LogRecipeToDiaryUseCase(FakeDiaryRepository(), dispatchers),
        )

        val events = handler.handle(
            flowOf(AiRecipeCommand.Generate(AiRecipePrompt(MealType.DINNER, 400), listOf("Каша"))),
        ).toList()

        assertEquals("Омлет", assertIs<AiRecipeEvent.Internal.RecipeGenerated>(events.last()).recipe.title)
        assertEquals(listOf(listOf("Каша"), listOf("Каша")), recipes.requestedParams.map { it.excludedTitles })
    }

    @Test
    fun weeklyPlanExcludesDishesOfEarlierDays() = runTest {
        val dispatchers = TestCoroutineDispatchers()
        val dish = Recipe(RecipeId("dish"), "Овощи", nutrition = NutritionFacts.ZERO)
        val recipes = FakeRecipeRepository().apply {
            planToReturn = MealPlan("plan", TargetPeriod.DAY, listOf(dish), NutritionFacts.ZERO, Money.ZERO)
        }
        val catalog = FakeCatalogRepository()
        val handler = AiRecipeCommandsFlowHandler(
            GenerateBudgetMenuUseCase(recipes, catalog, dispatchers),
            catalog, LogRecipeToDiaryUseCase(FakeDiaryRepository(), dispatchers),
        )

        handler.handle(
            flowOf(AiRecipeCommand.Generate(AiRecipePrompt(MealType.LUNCH, 2_000, planPeriod = AiPlanPeriod.WEEK))),
        ).toList()

        assertEquals(emptyList(), recipes.requestedParams.first().excludedTitles)
        assertEquals(listOf("Овощи"), recipes.requestedParams.last().excludedTitles)
    }

    @Test
    fun templateDishIsMarkedAsNotGeneratedByAi() = runTest {
        val dispatchers = TestCoroutineDispatchers()
        val dish = Recipe(RecipeId("template"), "Шаблон", nutrition = NutritionFacts.ZERO)
        val recipes = FakeRecipeRepository().apply {
            planToReturn = MealPlan(
                "plan", TargetPeriod.DINNER, listOf(dish), NutritionFacts.ZERO, Money.ZERO,
                source = MenuSource.FALLBACK,
            )
        }
        val catalog = FakeCatalogRepository()
        val handler = AiRecipeCommandsFlowHandler(
            GenerateBudgetMenuUseCase(recipes, catalog, dispatchers),
            catalog, LogRecipeToDiaryUseCase(FakeDiaryRepository(), dispatchers),
        )

        val events = handler.handle(flowOf(AiRecipeCommand.Generate(AiRecipePrompt(MealType.DINNER, 400)))).toList()

        assertTrue(assertIs<AiRecipeEvent.Internal.RecipeGenerated>(events.last()).isTemplate)
    }

    @Test
    fun cancelsInFlightGeneration() = runTest {
        val dispatchers = TestCoroutineDispatchers(kotlinx.coroutines.test.StandardTestDispatcher(testScheduler))
        val recipes = FakeRecipeRepository().apply { generateDelayMs = 10_000 }
        val catalog = FakeCatalogRepository()
        val handler = AiRecipeCommandsFlowHandler(
            GenerateBudgetMenuUseCase(recipes, catalog, dispatchers),
            catalog, LogRecipeToDiaryUseCase(FakeDiaryRepository(), dispatchers),
        )
        val events = handler.handle(kotlinx.coroutines.flow.flow {
            emit(AiRecipeCommand.Generate(AiRecipePrompt(MealType.DINNER, 400)))
            kotlinx.coroutines.delay(100)
            emit(AiRecipeCommand.Cancel)
        }).toList()
        assertEquals(1, recipes.generateCallCount)
        assertEquals(1, recipes.generateCancelledCount)
        assertTrue(events.all { it is AiRecipeEvent.Internal.ProgressUpdated })
    }

    @Test
    fun generatesAndSavesSelectedPortion() = runTest {
        val dispatchers = TestCoroutineDispatchers()
        val recipe = Recipe(RecipeId("recipe"), "Каша", totalWeightGrams = 200.0, nutrition = NutritionFacts(200.0, 10.0, 4.0, 31.0), estimatedCost = Money.fromMinor(15000))
        val recipes = FakeRecipeRepository().apply {
            planToReturn = MealPlan("plan",TargetPeriod.DINNER,listOf(recipe),recipe.nutrition,recipe.estimatedCost)
        }
        val catalog = FakeCatalogRepository()
        val handler = AiRecipeCommandsFlowHandler(GenerateBudgetMenuUseCase(recipes,catalog,dispatchers),catalog,
            LogRecipeToDiaryUseCase(FakeDiaryRepository(),dispatchers))
        val events = handler.handle(flowOf(AiRecipeCommand.Generate(AiRecipePrompt(MealType.DINNER,400)))).toList()
        assertIs<AiRecipeEvent.Internal.ProgressUpdated>(events.first())
        assertEquals(recipe,assertIs<AiRecipeEvent.Internal.RecipeGenerated>(events.last()).recipe)
        val repeated = handler.handle(flowOf(
            AiRecipeCommand.Generate(AiRecipePrompt(MealType.DINNER, 400), listOf(recipe.title)),
        )).toList()
        assertIs<AiRecipeEvent.Internal.GenerationFailed>(repeated.last())
        assertEquals(4, recipes.generateCallCount)

        val saved = handler.handle(flowOf(AiRecipeCommand.AddRecipeToDiary(recipe,MealType.DINNER,1000L))).toList().single()
        val record = assertIs<AiRecipeEvent.Internal.RecipeAddedToDiary>(saved).record
        assertEquals(1000L,record.recordedAt.toEpochMilliseconds())
        assertEquals(400.0,record.nutrition.calories)
        assertEquals(SyncStatus.PENDING,record.syncStatus)
    }
}
