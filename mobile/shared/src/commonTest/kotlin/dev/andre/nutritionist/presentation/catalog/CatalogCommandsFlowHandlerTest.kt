package dev.andre.nutritionist.presentation.catalog

import app.cash.turbine.test
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.network.ConnectivityObserver
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.fake.FakeCatalogRepository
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
            val dispatchers = testDispatchers(dispatcher)
            val connectivity = object : ConnectivityObserver {
                override val isConnected: StateFlow<Boolean> = MutableStateFlow(true)
            }

            val handler = CatalogCommandsFlowHandler(
                catalogRepository = catalogRepo,
                recipeCatalogRepository = recipeCatalogRepo,
                recipeRepository = recipeRepo,
                profileRepository = stubProfileRepo(),
                connectivityObserver = connectivity,
                userIdProvider = UserIdProvider { UserId("user-1") },
                dispatchers = dispatchers,
                debounceMillis = 100L,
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

                val product = loaded.products.single()
                val mine = product.copy(id = ProductId("mine"), authorId = UserId("user-1"), visibility = ContentVisibility.PRIVATE)
                val community = product.copy(id = ProductId("community"), authorId = UserId("user-2"))
                catalogRepo.products[mine.id] = mine
                catalogRepo.products[community.id] = community
                val query = CatalogCommand.SearchOnline(
                    query = product.name,
                    filterType = CatalogFilterType.PRODUCTS,
                    forceRefresh = true,
                    sources = setOf(CatalogSearchSource.MINE),
                )

                commands.emit(query)
                runCurrent()
                assertEquals(listOf(mine), assertIs<CatalogEvent.Internal.OnlineLoaded>(awaitItem()).products)

                commands.emit(query.copy(sources = setOf(CatalogSearchSource.COMMUNITY)))
                runCurrent()
                assertEquals(listOf(community), assertIs<CatalogEvent.Internal.OnlineLoaded>(awaitItem()).products)

                commands.emit(query.copy(sources = setOf(CatalogSearchSource.MINE, CatalogSearchSource.COMMUNITY)))
                runCurrent()
                assertEquals(setOf(mine, community), assertIs<CatalogEvent.Internal.OnlineLoaded>(awaitItem()).products.toSet())

                catalogRepo.searchResultHandler = { _, _, cursor ->
                    Result.success(if (cursor.isEmpty()) listOf(product) to "next" else listOf(mine) to "")
                }
                commands.emit(query)
                runCurrent()
                assertEquals(listOf(mine), assertIs<CatalogEvent.Internal.OnlineLoaded>(awaitItem()).products)

                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `mine tab learns recipes and products from the diary and own recipes`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val diary = dev.andre.nutritionist.fake.FakeDiaryRepository()
            val recipeCatalogRepo = FakeRecipeCatalogRepository()
            val handler = CatalogCommandsFlowHandler(
                catalogRepository = FakeCatalogRepository(),
                recipeCatalogRepository = recipeCatalogRepo,
                recipeRepository = FakeRecipeRepository(),
                profileRepository = stubProfileRepo(),
                connectivityObserver = object : ConnectivityObserver {
                    override val isConnected: StateFlow<Boolean> = MutableStateFlow(true)
                },
                userIdProvider = UserIdProvider { UserId("user-1") },
                dispatchers = testDispatchers(dispatcher),
                diaryRepository = diary,
            )
            fun record(type: dev.andre.nutritionist.domain.model.EntrySourceType, source: String?) =
                dev.andre.nutritionist.domain.model.MealRecord(
                    id = dev.andre.nutritionist.domain.model.MealRecordId.generate(),
                    mealType = dev.andre.nutritionist.domain.model.MealType.LUNCH,
                    recordedAt = kotlinx.datetime.Instant.fromEpochMilliseconds(1_765_000_000_000),
                    sourceType = type,
                    sourceId = source,
                    nameSnapshot = "Запись",
                    weightGrams = 100.0,
                    nutrition = NutritionFacts(100.0, 5.0, 5.0, 10.0),
                )
            diary.addEntry(record(dev.andre.nutritionist.domain.model.EntrySourceType.RECIPE, "soup"))
            diary.addEntry(record(dev.andre.nutritionist.domain.model.EntrySourceType.PRODUCT, "apple"))
            diary.addEntry(record(dev.andre.nutritionist.domain.model.EntrySourceType.CUSTOM, null))

            val commands = MutableSharedFlow<CatalogCommand>()
            handler.handle(commands).test {
                runCurrent()
                commands.emit(CatalogCommand.ObserveFavorites)
                runCurrent()
                val events = cancelAndConsumeRemainingEvents()
                    .filterIsInstance<app.cash.turbine.Event.Item<CatalogEvent>>()
                    .map { it.value }
                val mine = events.filterIsInstance<CatalogEvent.Internal.MineUpdated>().last()
                assertEquals(setOf(RecipeId("soup")), mine.diaryRecipeIds)
                assertEquals(setOf(ProductId("apple")), mine.diaryProductIds)
            }
        }
    }
}
