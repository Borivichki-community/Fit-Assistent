package dev.andre.nutritionist.recipe

import com.budgetntr.proto.catalog.v1.AveragePriceItem
import com.budgetntr.proto.catalog.v1.CatalogServiceGrpcKt
import com.budgetntr.proto.catalog.v1.CatalogSourceFilter
import com.budgetntr.proto.catalog.v1.GetAveragePricesRequest
import com.budgetntr.proto.catalog.v1.GetAveragePricesResponse
import com.budgetntr.proto.catalog.v1.NutritionFacts
import com.budgetntr.proto.catalog.v1.ProductItem
import com.budgetntr.proto.catalog.v1.SearchProductsRequest
import com.budgetntr.proto.catalog.v1.SearchProductsResponse
import com.budgetntr.proto.recipe.v1.GenerateMealPlanRequest
import com.budgetntr.proto.recipe.v1.GenerateWeekMenuRequest
import com.budgetntr.proto.recipe.v1.MenuSource
import com.budgetntr.proto.recipe.v1.RecipeAiServiceGrpcKt
import com.budgetntr.proto.recipe.v1.TargetNutrition
import com.budgetntr.proto.recipe.v1.TargetPeriod
import dev.andre.nutritionist.recipe.config.RecipeConfiguration
import dev.andre.nutritionist.recipe.config.RecipeProperties
import dev.andre.nutritionist.recipe.domain.model.CatalogProduct
import dev.andre.nutritionist.recipe.domain.model.MealPlanRequest
import dev.andre.nutritionist.recipe.domain.model.MenuRequest
import dev.andre.nutritionist.recipe.domain.model.ProductId
import dev.andre.nutritionist.recipe.domain.model.RequestContext
import dev.andre.nutritionist.recipe.domain.model.UserId
import dev.andre.nutritionist.recipe.domain.service.RecipeMenuService
import dev.andre.nutritionist.recipe.domain.service.ResilientMenuGenerator
import dev.andre.nutritionist.recipe.domain.validator.MenuValidator
import dev.andre.nutritionist.recipe.infrastructure.grpc.RecipeGrpcService
import dev.andre.nutritionist.recipe.infrastructure.grpc.RecipeIdentityInterceptor
import dev.andre.nutritionist.recipe.infrastructure.grpc.client.CatalogClient
import dev.andre.nutritionist.recipe.infrastructure.llm.prompt.MealPlanPromptBuilder
import dev.andre.nutritionist.recipe.infrastructure.redis.RedisMenuStore
import io.grpc.Context
import io.grpc.Metadata
import io.grpc.Status
import io.grpc.StatusException
import io.grpc.inprocess.InProcessChannelBuilder
import io.grpc.inprocess.InProcessServerBuilder
import io.grpc.stub.MetadataUtils
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.startsWith
import org.mockito.Mockito.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import tools.jackson.databind.json.JsonMapper
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import dev.andre.nutritionist.recipe.domain.model.TargetNutrition as DomainNutrition
import dev.andre.nutritionist.recipe.domain.model.TargetPeriod as DomainPeriod

class RecipeFlowTest {
    @Test
    fun `recipes stream validated days then final and use fallback when breaker is open`() {
        val settings = RecipeProperties(llmApiKey = "fake")
        val configuration = RecipeConfiguration()
        val json = JsonMapper.builder().build()
        val validator = MenuValidator(json, settings)
        val redis = mock(RedisMenuStore::class.java)
        val meters = SimpleMeterRegistry()
        val breakers = configuration.recipeCircuitBreakers(settings, meters)
        val request = MenuRequest(600, 5000)
        val product = CatalogProduct(ProductId(PRODUCT_ID), "Рис", 200.0, pricePer100gMinor = 150L)
        val payload = RecipeLlmTest.menuJson(PRODUCT_ID)
        val precomputed = validator.validate(payload, request, listOf(product))
        val paidCalls = AtomicInteger()
        val promptBuilder = MealPlanPromptBuilder(json)
        val generator =
            ResilientMenuGenerator(
                { _, _ ->
                    paidCalls.incrementAndGet()
                    payload
                },
                validator,
                promptBuilder,
                breakers,
                configuration.recipeRetries(settings),
                configuration.recipeTimeLimiter(settings),
            )
        val catalog = TestCatalog()
        val catalogName = InProcessServerBuilder.generateName()
        val catalogServer =
            InProcessServerBuilder
                .forName(catalogName)
                .directExecutor()
                .addService(catalog)
                .build()
                .start()
        val catalogChannel = InProcessChannelBuilder.forName(catalogName).directExecutor().build()
        try {
            val service = RecipeMenuService(CatalogClient(catalogChannel, settings), generator, validator, redis, settings, json, meters)
            val rpc = RecipeGrpcService(service)
            val requestProto =
                GenerateWeekMenuRequest
                    .newBuilder()
                    .setDailyCalories(600)
                    .setWeeklyBudgetMinor(5000)
                    .build()
            val context =
                Context.current().withValue(RecipeIdentityInterceptor.requestContext, RequestContext(UserId("test-user")))
            runBlocking {
                val flow = context.call { rpc.generateWeekMenu(requestProto) }
                val generated = flow.toList()
                assertEquals((1..7).toList(), generated.dropLast(1).map { it.dayReady.dayNumber })
                assertTrue(generated.last().hasFinal())
                assertEquals(MenuSource.MENU_SOURCE_GENERATED, generated.last().final.source)
                assertEquals(2, catalog.priceRequests.get())

                val resultKey = startsWith("recipe:result:")
                `when`(redis.read(resultKey)).thenReturn(precomputed)
                assertEquals(
                    MenuSource.MENU_SOURCE_CACHE,
                    flow
                        .toList()
                        .last()
                        .final.source,
                )
                `when`(redis.read(startsWith("recipe:result:"))).thenReturn(null)
                `when`(redis.read(startsWith("recipe:fallback:"))).thenReturn(precomputed)
                breakers.circuitBreaker("llm").transitionToOpenState()
                assertEquals(
                    MenuSource.MENU_SOURCE_FALLBACK,
                    flow
                        .toList()
                        .last()
                        .final.source,
                )
                assertEquals(1, paidCalls.get())
            }
            val recipeName = InProcessServerBuilder.generateName()
            val recipeServer =
                InProcessServerBuilder
                    .forName(recipeName)
                    .directExecutor()
                    .intercept(RecipeIdentityInterceptor())
                    .addService(rpc)
                    .build()
                    .start()
            val recipeChannel = InProcessChannelBuilder.forName(recipeName).directExecutor().build()
            try {
                val spoofed = Metadata().apply { put(CatalogClient.userHeader, "test-user") }
                val client =
                    RecipeAiServiceGrpcKt
                        .RecipeAiServiceCoroutineStub(recipeChannel)
                        .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(spoofed))
                val error = assertThrows(StatusException::class.java) { runBlocking { client.generateWeekMenu(requestProto).toList() } }
                assertEquals(Status.Code.UNAUTHENTICATED, error.status.code)
                assertEquals(1, paidCalls.get())
            } finally {
                recipeChannel.shutdownNow()
                recipeServer.shutdownNow()
            }
        } finally {
            catalogChannel.shutdownNow()
            catalogServer.shutdownNow()
        }
    }

    @Test
    fun `generateMealPlan returns validated meal plan for single meal`() {
        val settings = RecipeProperties(llmApiKey = "fake")
        val configuration = RecipeConfiguration()
        val json = JsonMapper.builder().build()
        val validator = MenuValidator(json, settings)
        val redis = mock(RedisMenuStore::class.java)
        val cacheKeys = mutableListOf<String>()
        runBlocking {
            `when`(redis.readMealPlan(anyString())).thenAnswer { call ->
                cacheKeys.add(call.getArgument(0))
                null
            }
        }
        val meters = SimpleMeterRegistry()
        val breakers = configuration.recipeCircuitBreakers(settings, meters)
        val mealPlanJson =
            """
            {
              "cooking_instructions": "Сварите рис в подсоленной воде 15 минут.",
              "meals": [
                {
                  "type": "dinner",
                  "title": "Отварной рис",
                  "cooking_time_minutes": 15,
                  "products": [
                    { "id": "$PRODUCT_ID", "grams": 150 }
                  ]
                }
              ]
            }
            """.trimIndent()

        val promptBuilder = MealPlanPromptBuilder(json)
        val generator =
            ResilientMenuGenerator(
                { _, _ -> mealPlanJson },
                validator,
                promptBuilder,
                breakers,
                configuration.recipeRetries(settings),
                configuration.recipeTimeLimiter(settings),
            )
        val catalog = TestCatalog()
        val catalogName = InProcessServerBuilder.generateName()
        val catalogServer =
            InProcessServerBuilder
                .forName(catalogName)
                .directExecutor()
                .addService(catalog)
                .build()
                .start()
        val catalogChannel = InProcessChannelBuilder.forName(catalogName).directExecutor().build()
        try {
            val service = RecipeMenuService(CatalogClient(catalogChannel, settings), generator, validator, redis, settings, json, meters)
            val rpc = RecipeGrpcService(service)
            val request =
                GenerateMealPlanRequest
                    .newBuilder()
                    .setPeriod(TargetPeriod.TARGET_PERIOD_DINNER)
                    .setTargetNutrition(
                        TargetNutrition
                            .newBuilder()
                            .setCalories(300.0)
                            .setProteinsGrams(10.0)
                            .build(),
                    ).setMaxBudgetMinor(25000)
                    .build()

            val response = runBlocking { rpc.generateMealPlan(request) }
            assertNotNull(response.planId)
            assertEquals(TargetPeriod.TARGET_PERIOD_DINNER, response.period)
            assertEquals(1, response.mealsCount)
            assertEquals("Отварной рис", response.mealsList[0].title)
            assertEquals(150.0 * 200.0 / 100.0, response.mealsList[0].nutrition.calories)
            // Без КБЖУ ингредиента сохранённый из ответа рецепт был бы пустым.
            assertEquals(
                200.0,
                response.mealsList[0]
                    .ingredientsList
                    .single()
                    .nutritionPer100G.calories,
            )
            assertTrue(response.cookingInstructions.isNotBlank())
            runBlocking { rpc.generateMealPlan(request.toBuilder().setUserNote("Без лактозы").build()) }
            assertEquals(2, cacheKeys.distinct().size)
        } finally {
            catalogChannel.shutdownNow()
            catalogServer.shutdownNow()
        }
    }

    @Test
    fun `the shared catalog is read once for requests that follow each other`() {
        val settings = RecipeProperties()
        val catalog = TestCatalog()
        val catalogName = InProcessServerBuilder.generateName()
        val catalogServer =
            InProcessServerBuilder
                .forName(catalogName)
                .directExecutor()
                .addService(catalog)
                .build()
                .start()
        val catalogChannel = InProcessChannelBuilder.forName(catalogName).directExecutor().build()
        try {
            val client = CatalogClient(catalogChannel, settings)
            val request = MealPlanRequest(DomainPeriod.DINNER, DomainNutrition(300.0, 20.0, 10.0, 30.0), 25_000)
            runBlocking {
                client.candidatesForMealPlan(request, RequestContext(UserId("first")))
                client.candidatesForMealPlan(request, RequestContext(UserId("second")))
            }
            // Общий список читается один раз, свои продукты - у каждого запроса.
            assertEquals(listOf("MINE", "MINE", "SHARED"), catalog.searches.sorted())
            // Первый запрос цен в этой заглушке всегда падает и повторяется.
            assertEquals(2, catalog.priceRequests.get())
        } finally {
            catalogChannel.shutdownNow()
            catalogServer.shutdownNow()
        }
    }

    @Test
    fun `fallback meal changes when the previous title is excluded`() {
        val settings = RecipeProperties(llmApiKey = "")
        val configuration = RecipeConfiguration()
        val json = JsonMapper.builder().build()
        val redis = mock(RedisMenuStore::class.java)
        val meters = SimpleMeterRegistry()
        val generator =
            ResilientMenuGenerator(
                { _, _ -> error("LLM must not be called without an API key") },
                MenuValidator(json, settings),
                MealPlanPromptBuilder(json),
                configuration.recipeCircuitBreakers(settings, meters),
                configuration.recipeRetries(settings),
                configuration.recipeTimeLimiter(settings),
            )
        val catalogName = InProcessServerBuilder.generateName()
        val catalogServer =
            InProcessServerBuilder
                .forName(catalogName)
                .directExecutor()
                .addService(TwoProductCatalog())
                .build()
                .start()
        val catalogChannel = InProcessChannelBuilder.forName(catalogName).directExecutor().build()
        try {
            val service =
                RecipeMenuService(
                    CatalogClient(catalogChannel, settings),
                    generator,
                    MenuValidator(json, settings),
                    redis,
                    settings,
                    json,
                    meters,
                )
            val rpc = RecipeGrpcService(service)
            val request =
                GenerateMealPlanRequest
                    .newBuilder()
                    .setPeriod(TargetPeriod.TARGET_PERIOD_DINNER)
                    .setTargetNutrition(TargetNutrition.newBuilder().setCalories(300.0))
                    .setMaxBudgetMinor(25000)
                    .build()

            val first = runBlocking { rpc.generateMealPlan(request) }.mealsList.single().title
            val second =
                runBlocking { rpc.generateMealPlan(request.toBuilder().addExcludedTitles(first).build()) }
                    .mealsList
                    .single()
                    .title
            val day = runBlocking { rpc.generateMealPlan(request.toBuilder().setPeriod(TargetPeriod.TARGET_PERIOD_DAY).build()) }
            assertEquals(
                4,
                day.mealsList
                    .map { it.type }
                    .distinct()
                    .size,
            )
            assertEquals(day.mealsList.sumOf { it.nutrition.calories }, day.totalNutrition.calories, 0.001)
            val bothShown = request.toBuilder().addAllExcludedTitles(listOf(first, second)).build()
            val third =
                runBlocking { rpc.generateMealPlan(bothShown) }
                    .mealsList
                    .single()
                    .title

            assertTrue(first != second, "Regeneration must offer another dish")
            assertTrue(third == first || third == second, "With every product shown the list is cycled")
        } finally {
            catalogChannel.shutdownNow()
            catalogServer.shutdownNow()
        }
    }

    private class TwoProductCatalog : CatalogServiceGrpcKt.CatalogServiceCoroutineImplBase() {
        override suspend fun searchProducts(request: SearchProductsRequest): SearchProductsResponse =
            SearchProductsResponse
                .newBuilder()
                .addProducts(product(PRODUCT_ID, "Рис"))
                .addProducts(product(SECOND_PRODUCT_ID, "Гречка"))
                .build()

        override suspend fun getAveragePrices(request: GetAveragePricesRequest): GetAveragePricesResponse =
            GetAveragePricesResponse
                .newBuilder()
                .addAllPrices(
                    request.productIdsList.map { id ->
                        AveragePriceItem
                            .newBuilder()
                            .setProductId(id)
                            .setCurrency("RUB")
                            .setRegionCount(1)
                            .setAveragePrice(15.0)
                            .build()
                    },
                ).build()

        private fun product(
            id: String,
            name: String,
        ): ProductItem =
            ProductItem
                .newBuilder()
                .setId(id)
                .setName(name)
                .setNutrition(NutritionFacts.newBuilder().setCaloriesPer100G(200.0))
                .build()
    }

    private class TestCatalog : CatalogServiceGrpcKt.CatalogServiceCoroutineImplBase() {
        val priceRequests = AtomicInteger()
        val searches = ConcurrentLinkedQueue<String>()

        override suspend fun searchProducts(request: SearchProductsRequest): SearchProductsResponse {
            searches.add(if (request.source == CatalogSourceFilter.CATALOG_SOURCE_FILTER_MINE) "MINE" else "SHARED")
            return SearchProductsResponse
                .newBuilder()
                .addProducts(
                    ProductItem
                        .newBuilder()
                        .setId(PRODUCT_ID)
                        .setName("Рис")
                        .setNutrition(NutritionFacts.newBuilder().setCaloriesPer100G(200.0)),
                ).build()
        }

        override suspend fun getAveragePrices(request: GetAveragePricesRequest): GetAveragePricesResponse {
            if (priceRequests.incrementAndGet() == 1) throw Status.UNAVAILABLE.asException()
            assertEquals(listOf(PRODUCT_ID), request.productIdsList)
            return GetAveragePricesResponse
                .newBuilder()
                .addPrices(
                    AveragePriceItem
                        .newBuilder()
                        .setProductId(PRODUCT_ID)
                        .setCurrency("RUB")
                        .setRegionCount(1)
                        .setAveragePrice(15.0),
                ).build()
        }
    }

    companion object {
        private const val PRODUCT_ID = "44b07415-2762-4e4d-82bb-bcb925805420"
        private const val SECOND_PRODUCT_ID = "9a1f0b52-4f4b-4a39-9f2e-2b0e6a7f1c11"
    }
}
