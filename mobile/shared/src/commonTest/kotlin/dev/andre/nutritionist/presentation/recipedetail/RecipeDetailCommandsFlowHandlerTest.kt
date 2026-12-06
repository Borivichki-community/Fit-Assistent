package dev.andre.nutritionist.presentation.recipedetail

import app.cash.turbine.test
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.asOwnCopy
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.usecase.LogRecipeToDiaryUseCase
import dev.andre.nutritionist.fake.FakeCatalogRepository
import dev.andre.nutritionist.fake.FakeDiaryRepository
import dev.andre.nutritionist.fake.FakeRecipeCatalogRepository
import dev.andre.nutritionist.fake.FakeRecipeRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeDetailCommandsFlowHandlerTest {

    private fun testDispatchers(dispatcher: CoroutineDispatcher): CoroutineDispatchers =
        object : CoroutineDispatchers {
            override val main: CoroutineDispatcher = dispatcher
            override val io: CoroutineDispatcher = dispatcher
            override val default: CoroutineDispatcher = dispatcher
            override val unconfined: CoroutineDispatcher = dispatcher
        }

    private fun stubProfileRepo(): ProfileRepository = object : ProfileRepository {
        override fun observeProfile(userId: UserId): Flow<Profile?> = flowOf(null)
        override suspend fun getProfile(userId: UserId): Profile? = null
        override suspend fun refreshProfile(userId: UserId): Result<Unit> = Result.success(Unit)
        override suspend fun updateProfile(profile: Profile): Result<Profile> = Result.success(profile)
    }

    @Test
    fun `editing a foreign recipe saves an own copy linked to the original`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val systemRecipe = Recipe(
                id = RecipeId("sys-1"),
                title = "Гречка",
                authorType = RecipeAuthorType.SYSTEM,
                authorId = UserId("system"),
                visibility = ContentVisibility.PUBLIC,
                nutrition = NutritionFacts(200.0, 10.0, 4.0, 30.0),
            )
            val recipeCatalogRepo = FakeRecipeCatalogRepository().apply {
                publicRecipes.add(systemRecipe)
            }
            val recipeRepo = FakeRecipeRepository()
            val catalogRepo = FakeCatalogRepository()
            val diaryRepo = FakeDiaryRepository()
            val dispatchers = testDispatchers(dispatcher)

            val handler = RecipeDetailCommandsFlowHandler(
                recipeCatalogRepository = recipeCatalogRepo,
                recipeRepository = recipeRepo,
                catalogRepository = catalogRepo,
                diaryRepository = diaryRepo,
                profileRepository = stubProfileRepo(),
                logRecipeToDiaryUseCase = LogRecipeToDiaryUseCase(diaryRepo, dispatchers),
                userIdProvider = UserIdProvider { UserId("user-42") },
                dispatchers = dispatchers,
                timeZone = TimeZone.UTC,
            )

            val commands = MutableSharedFlow<RecipeDetailCommand>()
            handler.handle(commands).test {
                runCurrent()
                commands.emit(
                    RecipeDetailCommand.Save(
                        isCreateMode = false,
                        isOwnedByUser = false,
                        recipe = systemRecipe.copy(title = "Моя гречка с маслом", overrideNutrition = true)
                            .asOwnCopy(RecipeId("copy-1"), UserId("user-42")),
                        copiedFrom = systemRecipe.id,
                        portionGrams = 150.0,
                        mealType = MealType.LUNCH,
                        originalMealRecord = null,
                        isFavorite = true,
                    ),
                )
                runCurrent()
                val saved = assertIs<RecipeDetailEvent.Internal.Saved>(awaitItem())
                assertEquals("copy-1", saved.recipe.id.raw)
                assertEquals(systemRecipe.id, saved.recipe.originRecipeId)
                assertEquals(UserId("user-42"), saved.recipe.authorId)
                assertEquals(ContentVisibility.PRIVATE, saved.recipe.visibility)
                assertEquals(systemRecipe.id, saved.copiedFrom)
                assertEquals("Моя гречка с маслом", saved.recipe.title)

                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `a dish added to another day lands on that day and not on the next one`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val recipe = Recipe(
                id = RecipeId("r-1"),
                title = "Омлет",
                visibility = ContentVisibility.PUBLIC,
                nutrition = NutritionFacts(150.0, 12.0, 10.0, 2.0),
            )
            val diaryRepo = FakeDiaryRepository()
            val dispatchers = testDispatchers(dispatcher)
            // Сегодня 7 декабря, поздний вечер; в календаре выбрано 9 декабря, и неделя отдаёт его полдень.
            val now = LocalDateTime(2026, 12, 7, 23, 30).toInstant(TimeZone.UTC).toEpochMilliseconds()
            val chosenNoon = LocalDateTime(2026, 12, 9, 12, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()
            val handler = RecipeDetailCommandsFlowHandler(
                recipeCatalogRepository = FakeRecipeCatalogRepository(),
                recipeRepository = FakeRecipeRepository(),
                catalogRepository = FakeCatalogRepository(),
                diaryRepository = diaryRepo,
                profileRepository = stubProfileRepo(),
                logRecipeToDiaryUseCase = LogRecipeToDiaryUseCase(diaryRepo, dispatchers),
                userIdProvider = UserIdProvider { UserId("user-42") },
                dispatchers = dispatchers,
                nowProvider = { now },
                timeZone = TimeZone.UTC,
            )

            val commands = MutableSharedFlow<RecipeDetailCommand>()
            handler.handle(commands).test {
                runCurrent()
                commands.emit(RecipeDetailCommand.AddToDiary(recipe, 150.0, MealType.BREAKFAST, chosenNoon))
                runCurrent()
                val added = assertIs<RecipeDetailEvent.Internal.AddedToDiary>(awaitItem())

                val day = added.record.recordedAt.toLocalDateTime(TimeZone.UTC)
                assertEquals(LocalDate(2026, 12, 9), day.date)
                assertEquals(MealType.BREAKFAST, added.record.mealType)
                cancelAndIgnoreRemainingEvents()
            }
        }
    }
}
