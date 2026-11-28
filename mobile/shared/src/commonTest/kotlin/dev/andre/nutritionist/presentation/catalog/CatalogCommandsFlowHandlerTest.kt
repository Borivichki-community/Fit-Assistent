package dev.andre.nutritionist.presentation.catalog

import app.cash.turbine.test
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.network.ConnectivityObserver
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogCommandsFlowHandlerTest {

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
    fun `online search queries catalog and recipe services while connectivity changes emit events`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val catalogRepo = FakeCatalogRepository().apply {
                val p = Product(
                    id = ProductId("p-1"),
                    name = "Кефир",
                    category = "DAIRY",
                    nutritionPer100g = NutritionFacts(40.0, 3.0, 1.0, 4.0),
                )
                products[p.id] = p
            }
            val recipeCatalogRepo = FakeRecipeCatalogRepository().apply {
                publicRecipes.add(
                    Recipe(
                        id = RecipeId("r-1"),
                        title = "Кефирный смузи",
                        visibility = ContentVisibility.PUBLIC,
                        nutrition = NutritionFacts(60.0, 3.5, 1.0, 8.0),
                    ),
                )
            }
            val recipeRepo = FakeRecipeRepository()
            val diaryRepo = FakeDiaryRepository()
            val dispatchers = testDispatchers(dispatcher)
            val connectivity = object : ConnectivityObserver {
                override val isConnected: StateFlow<Boolean> = MutableStateFlow(true)
            }

            val handler = CatalogCommandsFlowHandler(
                catalogRepository = catalogRepo,
                recipeCatalogRepository = recipeCatalogRepo,
                recipeRepository = recipeRepo,
                diaryRepository = diaryRepo,
                profileRepository = stubProfileRepo(),
                logRecipeToDiaryUseCase = LogRecipeToDiaryUseCase(diaryRepo, dispatchers),
                connectivityObserver = connectivity,
                userIdProvider = UserIdProvider { UserId("user-1") },
                dispatchers = dispatchers,
                debounceMillis = 100L,
                timeZone = TimeZone.UTC,
            )

            val commands = MutableSharedFlow<CatalogCommand>()
            handler.handle(commands).test {
                runCurrent()
                commands.emit(CatalogCommand.SearchOnline(query = "Кефир", filterType = CatalogFilterType.ALL))
                advanceTimeBy(110.milliseconds)
                runCurrent()

                val loaded = assertIs<CatalogEvent.Internal.OnlineLoaded>(awaitItem())
                assertEquals(1, loaded.products.size)
                assertEquals(1, loaded.recipes.size)

                val picked = catalogRepo.products.values.first()
                commands.emit(
                    CatalogCommand.AddProductToDiary(
                        product = picked,
                        mealType = MealType.BREAKFAST,
                        dateEpochMs = 0L,
                    ),
                )
                runCurrent()
                val added = assertIs<CatalogEvent.Internal.AddedToDiary>(awaitItem())
                assertEquals("Кефир", added.record.nameSnapshot)
                assertEquals(1, diaryRepo.addEntryCallCount)

                cancelAndIgnoreRemainingEvents()
            }
        }
    }
}
