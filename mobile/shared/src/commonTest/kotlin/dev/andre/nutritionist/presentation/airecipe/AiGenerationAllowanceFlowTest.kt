package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ActivityLevel
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.Gender
import dev.andre.nutritionist.domain.model.GoalType
import dev.andre.nutritionist.domain.model.MealPlan
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.NutritionGoal
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.ProfileId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.TargetPeriod
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.usecase.GenerateBudgetMenuUseCase
import dev.andre.nutritionist.domain.usecase.LogRecipeToDiaryUseCase
import dev.andre.nutritionist.fake.FakeCatalogRepository
import dev.andre.nutritionist.fake.FakeDiaryRepository
import dev.andre.nutritionist.fake.FakeRecipeRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant

class AiGenerationAllowanceFlowTest {
    private val me = UserId("me")
    private val day = LocalDate(2026, 12, 7)
    private val profile = Profile(
        id = ProfileId("p"),
        userId = me,
        heightCm = 180,
        weightKg = 75.0,
        gender = Gender.entries.first(),
        activityLevel = ActivityLevel.entries.first(),
        goalType = GoalType.entries.first(),
        nutritionGoal = NutritionGoal(targetCalories = 2000),
        weeklyBudget = 2800.0,
        updatedAt = Instant.parse("2026-12-01T00:00:00Z"),
    )
    private val dish = Recipe(RecipeId("dish"), "Овощи", nutrition = NutritionFacts.ZERO, mealType = MealType.LUNCH)
    private val recipes = FakeRecipeRepository().apply {
        planToReturn = MealPlan("plan", TargetPeriod.DAY, listOf(dish), NutritionFacts.ZERO, Money.ZERO)
    }

    private suspend fun diaryWith(mealType: MealType, calories: Double, rubles: Double) = FakeDiaryRepository().apply {
        addEntry(
            MealRecord(
                id = MealRecordId("eaten"),
                mealType = mealType,
                recordedAt = Instant.parse("2026-12-07T08:00:00Z"),
                sourceType = EntrySourceType.PRODUCT,
                nameSnapshot = "Съедено",
                weightGrams = 100.0,
                nutrition = NutritionFacts(calories = calories),
                cost = Money.fromRubles(rubles),
            ),
        )
    }

    private fun handler(diary: FakeDiaryRepository, dispatchers: TestCoroutineDispatchers): AiRecipeCommandsFlowHandler {
        val catalog = FakeCatalogRepository()
        return AiRecipeCommandsFlowHandler(
            GenerateBudgetMenuUseCase(recipes, catalog, dispatchers),
            catalog,
            LogRecipeToDiaryUseCase(diary, dispatchers),
            profileRepository = object : ProfileRepository {
                override fun observeProfile(userId: UserId): Flow<Profile?> = flowOf(profile)
                override suspend fun getProfile(userId: UserId): Profile = profile
                override suspend fun refreshProfile(userId: UserId): Result<Unit> = Result.success(Unit)
                override suspend fun updateProfile(profile: Profile): Result<Profile> = Result.success(profile)
            },
            userIdProvider = UserIdProvider { me },
            timeZone = TimeZone.UTC,
            diary = diary,
        )
    }

    private fun generate(prompt: AiRecipePrompt) = AiRecipeCommand.Generate(prompt, days = listOf(AiGenerationDay(day)))

    @Test
    fun `a day menu fits what the day has left and skips the filled breakfast`() = runTest {
        val handler = handler(diaryWith(MealType.BREAKFAST, 520.0, 120.0), TestCoroutineDispatchers())
        val prompt = AiRecipePrompt(MealType.LUNCH, 2_000, planPeriod = AiPlanPeriod.DAY, planDates = listOf(day))

        handler.handle(flowOf<AiRecipeCommand>(generate(prompt))).toList()

        val params = recipes.requestedParams.first()
        assertEquals(1480.0, params.targetCalories, 0.01)
        assertEquals(Money.fromRubles(280.0), params.maxBudget)
        assertEquals(listOf(MealType.LUNCH, MealType.DINNER, MealType.SNACK), params.mealTargets.map { it.mealType })
    }

    @Test
    fun `a slot dish gets the rest of the slot and a quarter of the budget minus what is in it`() = runTest {
        val handler = handler(diaryWith(MealType.LUNCH, 300.0, 60.0), TestCoroutineDispatchers())

        handler.handle(flowOf<AiRecipeCommand>(generate(AiRecipePrompt(MealType.LUNCH, 700)))).toList()

        val params = recipes.requestedParams.first()
        assertEquals(400.0, params.targetCalories, 0.01)
        assertEquals(Money.fromRubles(40.0), params.maxBudget)
    }

    @Test
    fun `a filled slot is not generated and says why`() = runTest {
        val handler = handler(diaryWith(MealType.BREAKFAST, 500.0, 10.0), TestCoroutineDispatchers())

        val last = handler.handle(flowOf<AiRecipeCommand>(generate(AiRecipePrompt(MealType.BREAKFAST, 500)))).toList().last()

        val error = assertIs<DomainError.ValidationError>(assertIs<AiRecipeEvent.Internal.GenerationFailed>(last).error)
        assertEquals("Норма этого приёма пищи уже набрана. Задайте калории вручную", error.reason)
        assertEquals(0, recipes.generateCallCount)
    }

    @Test
    fun `the preview shows the budget and calories left`() = runTest {
        val handler = handler(diaryWith(MealType.DINNER, 100.0, 30.0), TestCoroutineDispatchers())
        val command = AiRecipeCommand.LoadAllowance(AiRecipePrompt(MealType.DINNER, 600), AiGenerationDay(day))

        val event = handler.handle(flowOf<AiRecipeCommand>(command)).toList().single()

        val preview = assertIs<AiRecipeEvent.Internal.AllowanceLoaded>(event)
        assertEquals(500.0, preview.fitted?.calories)
        assertEquals(70, preview.budgetRub)
    }

    @Test
    fun `an overfilled slot shows nothing left instead of the whole slot norm`() = runTest {
        val handler = handler(diaryWith(MealType.BREAKFAST, 900.0, 30.0), TestCoroutineDispatchers())
        val prompt = AiRecipePrompt(MealType.BREAKFAST, 500)

        val event = handler.handle(flowOf<AiRecipeCommand>(AiRecipeCommand.LoadAllowance(prompt, AiGenerationDay(day))))
            .toList().single()

        val preview = assertIs<AiRecipeEvent.Internal.AllowanceLoaded>(event)
        assertEquals(0.0, preview.fitted?.calories)
        assertEquals(0.0, prompt.copy(fitted = preview.fitted).nutritionTarget.calories)
        assertEquals("Норма этого приёма пищи уже набрана", preview.note)
    }
}
