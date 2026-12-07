package dev.andre.nutritionist.recipe

import com.budgetntr.proto.catalog.v1.CatalogServiceGrpcKt
import com.budgetntr.proto.catalog.v1.GetProductRequest
import com.budgetntr.proto.catalog.v1.GetProductResponse
import com.budgetntr.proto.catalog.v1.NutritionFacts
import com.budgetntr.proto.catalog.v1.ProductItem
import com.budgetntr.proto.recipe.v1.AuthorType
import com.budgetntr.proto.recipe.v1.ContentVisibility
import com.budgetntr.proto.recipe.v1.CreateMealPlanRequest
import com.budgetntr.proto.recipe.v1.CreateRecipeRequest
import com.budgetntr.proto.recipe.v1.ForkRecipeRequest
import com.budgetntr.proto.recipe.v1.GetAuthorStatusRequest
import com.budgetntr.proto.recipe.v1.GetRecipeImageRequest
import com.budgetntr.proto.recipe.v1.GetRecipeRequest
import com.budgetntr.proto.recipe.v1.PublishRecipeRequest
import com.budgetntr.proto.recipe.v1.RecipeAiServiceGrpcKt
import com.budgetntr.proto.recipe.v1.RecipeIngredientProto
import com.budgetntr.proto.recipe.v1.RequestTrustedAuthorRequest
import com.budgetntr.proto.recipe.v1.SearchRecipesRequest
import com.budgetntr.proto.recipe.v1.SetRecipeImageRequest
import com.budgetntr.proto.recipe.v1.TagSelection
import com.budgetntr.proto.recipe.v1.UpdateRecipeRequest
import com.google.protobuf.ByteString
import dev.andre.nutritionist.recipe.config.RecipeProperties
import dev.andre.nutritionist.recipe.domain.service.ReadyDishSource
import dev.andre.nutritionist.recipe.domain.service.RecipeCatalogService
import dev.andre.nutritionist.recipe.domain.service.RecipeMenuService
import dev.andre.nutritionist.recipe.domain.service.RecipePublicationRules
import dev.andre.nutritionist.recipe.infrastructure.grpc.RecipeGrpcService
import dev.andre.nutritionist.recipe.infrastructure.grpc.RecipeIdentityInterceptor
import dev.andre.nutritionist.recipe.infrastructure.grpc.client.CatalogClient
import dev.andre.nutritionist.recipe.persistence.repository.RecipeRepository
import io.grpc.ManagedChannel
import io.grpc.Metadata
import io.grpc.Server
import io.grpc.ServerInterceptors
import io.grpc.Status
import io.grpc.StatusException
import io.grpc.inprocess.InProcessChannelBuilder
import io.grpc.inprocess.InProcessServerBuilder
import io.grpc.stub.MetadataUtils
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import java.util.Base64
import java.util.UUID

class RecipeCatalogGrpcIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var recipeGrpcService: RecipeGrpcService

    @Autowired
    private lateinit var recipeIdentityInterceptor: RecipeIdentityInterceptor

    @Autowired
    private lateinit var recipeRepository: RecipeRepository

    @Autowired
    private lateinit var recipeMenuService: RecipeMenuService

    @Autowired
    private lateinit var recipeCatalogService: RecipeCatalogService

    @Autowired
    private lateinit var jdbc: org.springframework.jdbc.core.JdbcTemplate

    @Autowired
    private lateinit var properties: RecipeProperties

    private lateinit var server: Server
    private lateinit var channel: ManagedChannel
    private lateinit var stub: RecipeAiServiceGrpcKt.RecipeAiServiceCoroutineStub

    @BeforeEach
    fun setUp() {
        val serverName = InProcessServerBuilder.generateName()
        server =
            InProcessServerBuilder
                .forName(serverName)
                .directExecutor()
                .addService(ServerInterceptors.intercept(recipeGrpcService, recipeIdentityInterceptor))
                .build()
                .start()

        channel = InProcessChannelBuilder.forName(serverName).directExecutor().build()
        stub = RecipeAiServiceGrpcKt.RecipeAiServiceCoroutineStub(channel)
    }

    @AfterEach
    fun tearDown() {
        channel.shutdownNow()
        server.shutdownNow()
    }

    private fun stubForUser(
        userId: String,
        roles: String = "ROLE_USER",
    ): RecipeAiServiceGrpcKt.RecipeAiServiceCoroutineStub {
        val headers =
            Metadata().apply {
                put(CatalogClient.userHeader, userId)
                put(CatalogClient.devBypassHeader, "true")
                put(Metadata.Key.of("x-user-roles", Metadata.ASCII_STRING_MARSHALLER), roles)
            }
        return stub.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
    }

    private fun oats() =
        RecipeIngredientProto
            .newBuilder()
            .setProductNameSnapshot("Овсянка")
            .setWeightGrams(100.0)
            .setCaloriesPer100G(360.0)
            .setCarbsPer100G(60.0)
            .build()

    @Test
    fun `search system recipes returns seeded recipes with pagination`() =
        runTest {
            val client = stubForUser("usr_search_test")
            val request =
                SearchRecipesRequest
                    .newBuilder()
                    .setAuthorType(AuthorType.AUTHOR_TYPE_SYSTEM)
                    .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PUBLIC)
                    .setPageSize(10)
                    .build()

            val response = client.searchRecipes(request)
            assertTrue(response.recipesCount >= 10, "Should return at least 10 system recipes")
            assertTrue(response.recipesList.all { it.authorType == AuthorType.AUTHOR_TYPE_SYSTEM })
            assertTrue(response.nextPageToken.isNotBlank(), "Next page token should not be blank")

            // Next page
            val nextRequest =
                SearchRecipesRequest
                    .newBuilder()
                    .setAuthorType(AuthorType.AUTHOR_TYPE_SYSTEM)
                    .setPageSize(10)
                    .setPageToken(response.nextPageToken)
                    .build()
            val nextResponse = client.searchRecipes(nextRequest)
            assertTrue(nextResponse.recipesCount > 0, "Second page should contain items")
        }

    @Test
    fun `the coach role sent by the gateway as base64 JSON marks the recipe author as a coach`() =
        runTest {
            val roles = Base64.getEncoder().encodeToString("""["ROLE_USER","ROLE_COACH"]""".toByteArray())

            val created =
                stubForUser("usr_gateway_coach", roles)
                    .createRecipe(
                        CreateRecipeRequest
                            .newBuilder()
                            .setTitle("Рецепт тренера")
                            .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PRIVATE)
                            .setServingsCount(1)
                            .build(),
                    ).recipe

            assertEquals(AuthorType.AUTHOR_TYPE_COACH, created.authorType)
        }

    @Test
    fun `found recipes come with their ingredients so the phone can open them offline`() =
        runTest {
            val response =
                stubForUser("usr_search_ingredients").searchRecipes(
                    SearchRecipesRequest
                        .newBuilder()
                        .setAuthorType(AuthorType.AUTHOR_TYPE_SYSTEM)
                        .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PUBLIC)
                        .setPageSize(30)
                        .build(),
                )

            assertTrue(response.recipesCount > 0)
            assertTrue(response.recipesList.all { it.ingredientsCount > 0 })
        }

    @Autowired
    private lateinit var systemDishes: ReadyDishSource

    @Test
    fun `system recipes serve as ready dishes with their ingredients`() =
        runTest {
            val dishes = systemDishes.dishes()

            assertTrue(dishes.size >= 80, "Found ${dishes.size}")
            assertTrue(dishes.all { dish -> dish.ingredients.isNotEmpty() })
        }

    @Autowired
    private lateinit var llmSettings: RecipeProperties

    @Test
    fun `providers without keys stay switched off`() {
        assertEquals(setOf("groq", "cloudflare", "openrouter", "ollama", "custom"), llmSettings.providers.map { it.name }.toSet())
        assertTrue(llmSettings.providers.none { it.isEnabled })
    }

    @Test
    fun `create user recipe calculates nutrition per 100g correctly`() =
        runTest {
            val userId = "usr_create_test"
            val client = stubForUser(userId)

            // 100g product A (100 kcal, 10g prot, 5g fat, 20g carb) + 100g product B (200 kcal, 20g prot, 10g fat, 40g carb)
            // Total weight = 200g. Per 100g = 150 kcal, 15g prot, 7.5g fat, 30g carb
            val ing1 =
                RecipeIngredientProto
                    .newBuilder()
                    .setProductNameSnapshot("Ингредиент 1")
                    .setWeightGrams(100.0)
                    .setCaloriesPer100G(100.0)
                    .setProteinsPer100G(10.0)
                    .setFatsPer100G(5.0)
                    .setCarbsPer100G(20.0)
                    .build()
            val ing2 =
                RecipeIngredientProto
                    .newBuilder()
                    .setProductNameSnapshot("Ингредиент 2")
                    .setWeightGrams(100.0)
                    .setCaloriesPer100G(200.0)
                    .setProteinsPer100G(20.0)
                    .setFatsPer100G(10.0)
                    .setCarbsPer100G(40.0)
                    .build()

            val createReq =
                CreateRecipeRequest
                    .newBuilder()
                    .setTitle("Тестовый омлет")
                    .setDescription("Описание омлета")
                    .setInstructions("Взбейте и пожарьте")
                    .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PRIVATE)
                    .setServingsCount(2)
                    .addAllIngredients(listOf(ing1, ing2))
                    .build()

            val response = client.createRecipe(createReq)
            val created = response.recipe

            assertNotNull(created.id)
            assertEquals(userId, created.authorId)
            assertEquals(200.0, created.totalWeightG, 0.01)
            assertEquals(150.0, created.caloriesPer100G, 0.01)
            assertEquals(15.0, created.proteinsPer100G, 0.01)
            assertEquals(7.5, created.fatsPer100G, 0.01)
            assertEquals(30.0, created.carbsPer100G, 0.01)
            assertEquals(2, created.ingredientsCount)
        }

    @Test
    fun `ingredients saved without nutrition take it from the catalog also when an old recipe is opened`() =
        runTest {
            val productId = UUID.randomUUID().toString()
            val bare =
                RecipeIngredientProto
                    .newBuilder()
                    .setProductId(productId)
                    .setProductNameSnapshot("Гречка отварная")
                    .setWeightGrams(300.0)
                    .build()

            fun draft(title: String) =
                CreateRecipeRequest
                    .newBuilder()
                    .setTitle(title)
                    .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PRIVATE)
                    .setServingsCount(1)
                    .addIngredients(bare)
                    .build()
            // Каталога нет: рецепт сохраняется пустым, как это было с составом от ИИ.
            val empty = stubForUser("usr_bare").createRecipe(draft("Пустой рецепт")).recipe
            assertEquals(0.0, empty.caloriesPer100G, 0.01)

            val catalogName = InProcessServerBuilder.generateName()
            val catalog =
                InProcessServerBuilder
                    .forName(catalogName)
                    .directExecutor()
                    .addService(BuckwheatCatalog())
                    .build()
                    .start()
            val catalogChannel = InProcessChannelBuilder.forName(catalogName).directExecutor().build()
            val name = InProcessServerBuilder.generateName()
            val withCatalog =
                InProcessServerBuilder
                    .forName(name)
                    .directExecutor()
                    .addService(
                        ServerInterceptors.intercept(
                            RecipeGrpcService(
                                recipe = recipeMenuService,
                                catalogService = recipeCatalogService,
                                catalogClient = CatalogClient(catalogChannel, properties),
                            ),
                            recipeIdentityInterceptor,
                        ),
                    ).build()
                    .start()
            val serviceChannel = InProcessChannelBuilder.forName(name).directExecutor().build()
            try {
                val headers =
                    Metadata().apply {
                        put(CatalogClient.userHeader, "usr_bare")
                        put(CatalogClient.devBypassHeader, "true")
                    }
                val client =
                    RecipeAiServiceGrpcKt
                        .RecipeAiServiceCoroutineStub(serviceChannel)
                        .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))

                val created = client.createRecipe(draft("Новый рецепт")).recipe
                assertEquals(92.0, created.caloriesPer100G, 0.01)
                assertEquals(3.38, created.ingredientsList.single().proteinsPer100G, 0.01)

                val opened = client.getRecipe(GetRecipeRequest.newBuilder().setRecipeId(empty.id).build()).recipe
                assertEquals(92.0, opened.caloriesPer100G, 0.01)
                assertEquals(92.0, opened.ingredientsList.single().caloriesPer100G, 0.01)
            } finally {
                serviceChannel.shutdownNow()
                withCatalog.shutdownNow()
                catalogChannel.shutdownNow()
                catalog.shutdownNow()
            }
        }

    private class BuckwheatCatalog : CatalogServiceGrpcKt.CatalogServiceCoroutineImplBase() {
        override suspend fun getProduct(request: GetProductRequest): GetProductResponse =
            GetProductResponse
                .newBuilder()
                .setProduct(
                    ProductItem
                        .newBuilder()
                        .setId(request.productId)
                        .setNutrition(NutritionFacts.newBuilder().setCaloriesPer100G(92.0).setProteinsPer100G(3.38)),
                ).build()
    }

    @Test
    fun `author filter returns only public recipes and closed author forbids forking`() =
        runTest {
            val author = "usr_privacy_author"
            val authorClient = stubForUser(author)

            fun draft(
                title: String,
                visibility: ContentVisibility,
            ) = CreateRecipeRequest
                .newBuilder()
                .setTitle(title)
                .setVisibility(visibility)
                .setServingsCount(1)
                .addIngredients(oats())
                .build()
            val published = authorClient.createRecipe(draft("Открытый рецепт", ContentVisibility.CONTENT_VISIBILITY_PUBLIC)).recipe
            authorClient.createRecipe(draft("Черновик автора", ContentVisibility.CONTENT_VISIBILITY_PRIVATE))

            val reader = stubForUser("usr_privacy_reader")
            val found =
                reader.searchRecipes(
                    SearchRecipesRequest
                        .newBuilder()
                        .setAuthorId(author)
                        .setPageSize(20)
                        .build(),
                )
            assertEquals(listOf(published.id), found.recipesList.map { it.id })

            // Сервис с закрытым автором: копирование запрещено, чтение остаётся.
            val askedFor = mutableListOf<String>()
            val closed =
                RecipeGrpcService(
                    recipe = recipeMenuService,
                    catalogService = recipeCatalogService,
                    authorPrivacy = { authorId, _ ->
                        askedFor.add(authorId)
                        false
                    },
                )
            val name = InProcessServerBuilder.generateName()
            val closedServer =
                InProcessServerBuilder
                    .forName(name)
                    .directExecutor()
                    .addService(ServerInterceptors.intercept(closed, recipeIdentityInterceptor))
                    .build()
                    .start()
            val closedChannel = InProcessChannelBuilder.forName(name).directExecutor().build()
            try {
                val headers =
                    Metadata().apply {
                        put(CatalogClient.userHeader, "usr_privacy_reader")
                        put(CatalogClient.devBypassHeader, "true")
                    }
                val closedStub =
                    RecipeAiServiceGrpcKt
                        .RecipeAiServiceCoroutineStub(closedChannel)
                        .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
                val denied =
                    runCatching {
                        closedStub.forkRecipe(ForkRecipeRequest.newBuilder().setSourceRecipeId(published.id).build())
                    }.exceptionOrNull()
                assertEquals(Status.Code.PERMISSION_DENIED, Status.fromThrowable(requireNotNull(denied)).code)
                assertEquals(listOf(author), askedFor)
            } finally {
                closedChannel.shutdownNow()
                closedServer.shutdownNow()
            }
        }

    @Test
    fun `fork system recipe copies data and isolates from origin`() =
        runTest {
            val user1 = "usr_fork_1"
            val client = stubForUser(user1)

            // Find a system recipe
            val search =
                client.searchRecipes(
                    SearchRecipesRequest
                        .newBuilder()
                        .setAuthorType(AuthorType.AUTHOR_TYPE_SYSTEM)
                        .setPageSize(1)
                        .build(),
                )
            val origin = search.recipesList.first()

            val forkReq =
                ForkRecipeRequest
                    .newBuilder()
                    .setSourceRecipeId(origin.id)
                    .setNewTitle("Моя кастомная овсянка")
                    .build()

            val forkResp = client.forkRecipe(forkReq)
            val forked = forkResp.recipe

            assertNotNull(forked.id)
            assertTrue(forked.id != origin.id)
            assertEquals(origin.id, forked.originRecipeId)
            assertEquals(user1, forked.authorId)
            assertEquals("Моя кастомная овсянка", forked.title)
            assertEquals(ContentVisibility.CONTENT_VISIBILITY_PRIVATE, forked.visibility)

            // Update forked recipe
            val updateReq =
                UpdateRecipeRequest
                    .newBuilder()
                    .setRecipeId(forked.id)
                    .setTitle("Овсянка с бананом")
                    .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PRIVATE)
                    .setServingsCount(1)
                    .addAllIngredients(forked.ingredientsList)
                    .build()
            val updateResp = client.updateRecipe(updateReq)
            assertEquals("Овсянка с бананом", updateResp.recipe.title)

            // Verify original is untouched
            val getOrigin = client.getRecipe(GetRecipeRequest.newBuilder().setRecipeId(origin.id).build())
            assertEquals(origin.title, getOrigin.recipe.title)
        }

    @Test
    fun `publish recipe changes visibility and other users can view it`() =
        runTest {
            val owner = "usr_owner_pub"
            val otherUser = "usr_other_reader"
            val ownerClient = stubForUser(owner)
            val otherClient = stubForUser(otherUser)

            val createReq =
                CreateRecipeRequest
                    .newBuilder()
                    .setTitle("Секретный десерт")
                    .addIngredients(oats())
                    .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PRIVATE)
                    .setServingsCount(1)
                    .build()
            val recipe = ownerClient.createRecipe(createReq).recipe

            // Other user cannot view private recipe
            val err =
                assertThrows<StatusException> {
                    otherClient.getRecipe(GetRecipeRequest.newBuilder().setRecipeId(recipe.id).build())
                }
            assertEquals(Status.Code.PERMISSION_DENIED, err.status.code)

            // Owner publishes recipe
            val publishReq =
                PublishRecipeRequest
                    .newBuilder()
                    .setRecipeId(recipe.id)
                    .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PUBLIC)
                    .build()
            val published = ownerClient.publishRecipe(publishReq).recipe
            assertEquals(ContentVisibility.CONTENT_VISIBILITY_PUBLIC, published.visibility)

            // Now other user can view it
            val readByOther = otherClient.getRecipe(GetRecipeRequest.newBuilder().setRecipeId(recipe.id).build())
            assertEquals(recipe.id, readByOther.recipe.id)
            assertEquals("Секретный десерт", readByOther.recipe.title)
        }

    @Test
    fun `publication refuses links and is limited per day`() =
        runTest {
            val client = stubForUser("usr_publication_limit")

            fun draft(title: String) =
                CreateRecipeRequest
                    .newBuilder()
                    .setTitle(title)
                    .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PUBLIC)
                    .setServingsCount(1)
                    .addIngredients(oats())
                    .build()

            val refused = assertThrows<StatusException> { client.createRecipe(draft("Читай www.spam.example")) }
            assertEquals(Status.Code.INVALID_ARGUMENT, refused.status.code)

            repeat(RecipePublicationRules.DAILY_LIMIT) { client.createRecipe(draft("Каша $it")) }
            val limited = assertThrows<StatusException> { client.createRecipe(draft("Лишняя каша")) }
            assertEquals(Status.Code.RESOURCE_EXHAUSTED, limited.status.code)
        }

    @Test
    fun `ordinary profile stops at the published limit until it is trusted`() =
        runTest {
            val user = "usr_trusted_candidate"
            val client = stubForUser(user)

            fun draft(title: String) =
                CreateRecipeRequest
                    .newBuilder()
                    .setTitle(title)
                    .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PUBLIC)
                    .setServingsCount(1)
                    .addIngredients(oats())
                    .build()

            repeat(RecipePublicationRules.UNTRUSTED_LIMIT) { client.createRecipe(draft("Блюдо $it")) }
            // Вчерашние публикации не мешают проверить общий предел отдельно от суточного.
            jdbc.update("update recipes set published_at = now() - interval '2 days' where author_id = ?", user)

            val limited = assertThrows<StatusException> { client.createRecipe(draft("Ещё блюдо")) }
            assertTrue(requireNotNull(limited.status.description).contains("доверенный профиль"))

            val asked =
                client.requestTrustedAuthor(RequestTrustedAuthorRequest.newBuilder().setMessage("Я повар").build())
            assertEquals("PENDING", asked.requestState)
            assertEquals(RecipePublicationRules.UNTRUSTED_LIMIT, asked.publishedRecipes)
            assertEquals(RecipePublicationRules.UNTRUSTED_LIMIT, asked.publishedLimit)

            jdbc.update("update trusted_authors set state = 'APPROVED' where user_id = ?", user)

            client.createRecipe(draft("Ещё блюдо"))
            val trusted = client.getAuthorStatus(GetAuthorStatusRequest.getDefaultInstance())
            assertEquals(0, trusted.publishedLimit)
        }

    @Test
    fun `ordinary profile publishes only a few meal plans`() =
        runTest {
            val user = "usr_many_plans"
            val client = stubForUser(user)

            fun draft(title: String) =
                CreateMealPlanRequest
                    .newBuilder()
                    .setTitle(title)
                    .setDurationDays(1)
                    .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PUBLIC)
                    .build()

            repeat(RecipePublicationRules.UNTRUSTED_PLAN_LIMIT) { client.createMealPlan(draft("План $it")) }
            val limited = assertThrows<StatusException> { client.createMealPlan(draft("Лишний план")) }
            assertEquals(Status.Code.RESOURCE_EXHAUSTED, limited.status.code)

            jdbc.update(
                "insert into trusted_authors (user_id, state, requested_at) values (?, 'APPROVED', now())",
                user,
            )
            client.createMealPlan(draft("Лишний план"))
        }

    @Test
    fun `update recipe with override_nutrition persists manual kbju values`() =
        runTest {
            val ownerClient = stubForUser("usr_override_kbju")
            val createReq =
                CreateRecipeRequest
                    .newBuilder()
                    .setTitle("Авторское блюдо")
                    .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PRIVATE)
                    .setServingsCount(1)
                    .addIngredients(
                        com.budgetntr.proto.recipe.v1.RecipeIngredientProto
                            .newBuilder()
                            .setProductNameSnapshot("Овсянка")
                            .setWeightGrams(100.0)
                            .setCaloriesPer100G(350.0)
                            .setProteinsPer100G(12.0)
                            .setFatsPer100G(6.0)
                            .setCarbsPer100G(60.0)
                            .build(),
                    ).build()
            val created = ownerClient.createRecipe(createReq).recipe

            val updateReq =
                UpdateRecipeRequest
                    .newBuilder()
                    .setRecipeId(created.id)
                    .setTitle("Авторское блюдо (ручной КБЖУ)")
                    .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PRIVATE)
                    .setServingsCount(1)
                    .addAllIngredients(created.ingredientsList)
                    .setOverrideNutrition(true)
                    .setCaloriesPer100G(420.0)
                    .setProteinsPer100G(25.0)
                    .setFatsPer100G(10.0)
                    .setCarbsPer100G(55.0)
                    .build()
            val updated = ownerClient.updateRecipe(updateReq).recipe

            assertEquals(420.0, updated.caloriesPer100G, 0.01)
            assertEquals(25.0, updated.proteinsPer100G, 0.01)
            assertEquals(10.0, updated.fatsPer100G, 0.01)
            assertEquals(55.0, updated.carbsPer100G, 0.01)

            val fetched = ownerClient.getRecipe(GetRecipeRequest.newBuilder().setRecipeId(created.id).build()).recipe
            assertEquals(420.0, fetched.caloriesPer100G, 0.01)
            assertEquals(25.0, fetched.proteinsPer100G, 0.01)
        }

    @Test
    fun `author tags are validated searchable and copied with the recipe`() =
        runTest {
            val author = stubForUser("usr_tag_recipe_author")

            fun draft(vararg tags: String) =
                CreateRecipeRequest
                    .newBuilder()
                    .setTitle("Боул с отметками")
                    .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PRIVATE)
                    .setServingsCount(1)
                    .addIngredients(oats())
                    .addAllTags(tags.toList())
                    .build()
            val rejected = assertThrows<StatusException> { author.createRecipe(draft("SUPERFOOD")) }
            assertEquals(Status.Code.INVALID_ARGUMENT, rejected.status.code)

            val created = author.createRecipe(draft("VEGAN", "LENTEN")).recipe
            assertEquals(listOf("LENTEN", "VEGAN"), created.tagsList.toList())

            suspend fun search(vararg tags: String) =
                author
                    .searchRecipes(
                        SearchRecipesRequest
                            .newBuilder()
                            .setQuery("Боул с отметками")
                            .setPageSize(10)
                            .addAllTags(tags.toList())
                            .build(),
                    ).recipesList
            assertEquals(listOf(created.id), search("VEGAN", "LENTEN").map { it.id })
            assertTrue(search("VEGAN", "HALAL").isEmpty())

            val update =
                UpdateRecipeRequest
                    .newBuilder()
                    .setRecipeId(created.id)
                    .setTitle(created.title)
                    .setVisibility(created.visibility)
                    .setServingsCount(1)
            val unchanged = author.updateRecipe(update.build()).recipe
            assertEquals(listOf("LENTEN", "VEGAN"), unchanged.tagsList.toList())

            val forkRequest = ForkRecipeRequest.newBuilder().setSourceRecipeId(created.id)
            val copy = author.forkRecipe(forkRequest.build()).recipe
            assertEquals(listOf("LENTEN", "VEGAN"), copy.tagsList.toList())

            val cleared = author.updateRecipe(update.setTagSelection(TagSelection.getDefaultInstance()).build()).recipe
            assertTrue(cleared.tagsList.isEmpty())
            val reloaded = author.getRecipe(GetRecipeRequest.newBuilder().setRecipeId(created.id).build()).recipe
            assertTrue(reloaded.tagsList.isEmpty())
        }

    @Test
    fun `recipe photo belongs to the author and is copied with the recipe`() =
        runTest {
            val author = stubForUser("usr_photo_recipe_author")
            val reader = stubForUser("usr_photo_recipe_reader")
            val recipe =
                author
                    .createRecipe(
                        CreateRecipeRequest
                            .newBuilder()
                            .setTitle("Рецепт с фото")
                            .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PRIVATE)
                            .setServingsCount(1)
                            .build(),
                    ).recipe
            val upload =
                SetRecipeImageRequest
                    .newBuilder()
                    .setRecipeId(recipe.id)
                    .setContent(samplePhoto())
                    .build()

            val denied = assertThrows<StatusException> { reader.setRecipeImage(upload) }
            assertEquals(Status.Code.PERMISSION_DENIED, denied.status.code)
            val imageId = author.setRecipeImage(upload).recipe.imageId
            assertTrue(imageId.isNotBlank())
            val request = GetRecipeImageRequest.newBuilder().setImageId(imageId).build()
            val hidden = assertThrows<StatusException> { reader.getRecipeImage(request) }
            assertEquals(Status.Code.NOT_FOUND, hidden.status.code)

            val copy = author.forkRecipe(ForkRecipeRequest.newBuilder().setSourceRecipeId(recipe.id).build()).recipe
            assertEquals(imageId, copy.imageId)
            val removed = author.setRecipeImage(upload.toBuilder().clearContent().build()).recipe
            assertEquals("", removed.imageId)
            // Копия хранит собственное фото.
            assertTrue(author.getRecipeImage(request).content.size() > 0)
        }

    private fun samplePhoto(width: Int = 40): ByteString {
        val bytes = java.io.ByteArrayOutputStream()
        javax.imageio.ImageIO.write(
            java.awt.image.BufferedImage(width, 20, java.awt.image.BufferedImage.TYPE_INT_RGB),
            "png",
            bytes,
        )
        return ByteString.copyFrom(bytes.toByteArray())
    }
}
