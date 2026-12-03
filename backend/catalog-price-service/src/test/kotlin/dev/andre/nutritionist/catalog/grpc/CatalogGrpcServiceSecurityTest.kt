package dev.andre.nutritionist.catalog.grpc

import com.budgetntr.proto.catalog.v1.CatalogServiceGrpcKt
import com.budgetntr.proto.catalog.v1.CreateProductRequest
import com.budgetntr.proto.catalog.v1.GetAveragePricesRequest
import com.budgetntr.proto.catalog.v1.GetProductImageRequest
import com.budgetntr.proto.catalog.v1.GetProductRequest
import com.budgetntr.proto.catalog.v1.NutritionFacts
import com.budgetntr.proto.catalog.v1.PublishProductRequest
import com.budgetntr.proto.catalog.v1.SearchProductsRequest
import com.budgetntr.proto.catalog.v1.SetProductImageRequest
import com.budgetntr.proto.catalog.v1.TagSelection
import com.budgetntr.proto.catalog.v1.UpdateProductRequest
import com.budgetntr.proto.catalog.v1.UpsertPriceRequest
import com.google.protobuf.ByteString
import dev.andre.nutritionist.catalog.AbstractPostgresIntegrationTest
import dev.andre.nutritionist.catalog.grpc.interceptor.GrpcExceptionInterceptor
import dev.andre.nutritionist.catalog.grpc.security.SecurityGrpcInterceptor
import dev.andre.nutritionist.catalog.persistence.entity.ProductEntity
import dev.andre.nutritionist.catalog.persistence.entity.RegionEntity
import dev.andre.nutritionist.catalog.persistence.repository.ProductJpaRepository
import dev.andre.nutritionist.catalog.persistence.repository.RegionJpaRepository
import dev.andre.nutritionist.catalog.persistence.repository.RegionalPriceJpaRepository
import dev.andre.nutritionist.catalog.service.PublicationRules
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
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.math.BigDecimal
import java.util.Base64

class CatalogGrpcServiceSecurityTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var catalogGrpcService: CatalogGrpcService

    @Autowired
    private lateinit var grpcExceptionInterceptor: GrpcExceptionInterceptor

    @Autowired
    private lateinit var securityGrpcInterceptor: SecurityGrpcInterceptor

    @Autowired
    private lateinit var productRepository: ProductJpaRepository

    @Autowired
    private lateinit var regionRepository: RegionJpaRepository

    @Autowired
    private lateinit var regionalPriceRepository: RegionalPriceJpaRepository

    @Autowired
    private lateinit var jdbc: org.springframework.jdbc.core.JdbcTemplate

    private lateinit var server: Server
    private lateinit var channel: ManagedChannel
    private lateinit var stub: CatalogServiceGrpcKt.CatalogServiceCoroutineStub

    private lateinit var testRegion: RegionEntity
    private lateinit var testProduct: ProductEntity

    @BeforeEach
    fun setUp() {
        testRegion =
            regionRepository.findByName("Центральный ФО")
                ?: regionRepository.save(RegionEntity(name = "Центральный ФО"))
        testProduct =
            productRepository.findByBarcode("4609999999999")
                ?: productRepository.save(
                    ProductEntity(
                        name = "Овсянка 500г",
                        barcode = "4609999999999",
                        category = "GRAINS",
                        caloriesPer100g = BigDecimal("350.00"),
                        proteinsPer100g = BigDecimal("12.00"),
                        fatsPer100g = BigDecimal("6.00"),
                        carbsPer100g = BigDecimal("60.00"),
                    ),
                )
        regionalPriceRepository.deleteAll(regionalPriceRepository.findByProductId(testProduct.id))

        val serverName = InProcessServerBuilder.generateName()
        server =
            InProcessServerBuilder
                .forName(serverName)
                .directExecutor()
                .addService(
                    ServerInterceptors.intercept(
                        catalogGrpcService,
                        grpcExceptionInterceptor,
                        securityGrpcInterceptor,
                    ),
                ).build()
                .start()

        channel =
            InProcessChannelBuilder
                .forName(serverName)
                .directExecutor()
                .build()

        stub = CatalogServiceGrpcKt.CatalogServiceCoroutineStub(channel)
    }

    @AfterEach
    fun tearDown() {
        channel.shutdownNow()
        server.shutdownNow()
    }

    private fun stubWithAuth(
        userId: String? = null,
        roles: String? = null,
    ): CatalogServiceGrpcKt.CatalogServiceCoroutineStub {
        val headers = Metadata()
        userId?.let { headers.put(SecurityGrpcInterceptor.X_USER_ID_HEADER, it) }
        roles?.let { headers.put(SecurityGrpcInterceptor.X_USER_ROLES_HEADER, it) }
        return stub.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
    }

    private suspend inline fun <reified T : Throwable> assertThrowsSuspend(crossinline block: suspend () -> Unit): T {
        try {
            block()
        } catch (e: Throwable) {
            if (e is T) return e
            throw AssertionError("Expected exception of type ${T::class.java.name}, but caught ${e::class.java.name}", e)
        }
        throw AssertionError("Expected exception of type ${T::class.java.name}, but no exception was thrown")
    }

    @Test
    fun `upsertPrice by unauthenticated caller returns UNAUTHENTICATED`() =
        runTest {
            val request =
                UpsertPriceRequest
                    .newBuilder()
                    .setProductId(testProduct.id.toString())
                    .setRegionId(testRegion.id.toString())
                    .setPrice(89.90)
                    .build()

            val exception =
                assertThrowsSuspend<StatusException> {
                    stub.upsertPrice(request)
                }

            assertEquals(Status.Code.UNAUTHENTICATED, exception.status.code)
        }

    @Test
    fun `upsertPrice by regular user without admin role returns PERMISSION_DENIED`() =
        runTest {
            val client = stubWithAuth(userId = "usr_regular_1", roles = "ROLE_USER")

            val request =
                UpsertPriceRequest
                    .newBuilder()
                    .setProductId(testProduct.id.toString())
                    .setRegionId(testRegion.id.toString())
                    .setPrice(89.90)
                    .build()

            val exception =
                assertThrowsSuspend<StatusException> {
                    client.upsertPrice(request)
                }

            assertEquals(Status.Code.PERMISSION_DENIED, exception.status.code)
        }

    @Test
    fun `upsertPrice by admin role succeeds and creates regional price`() =
        runTest {
            val client = stubWithAuth(userId = "usr_admin_1", roles = "ROLE_ADMIN,ROLE_USER")

            val request =
                UpsertPriceRequest
                    .newBuilder()
                    .setProductId(testProduct.id.toString())
                    .setRegionId(testRegion.id.toString())
                    .setPrice(89.90)
                    .setCurrency("RUB")
                    .setUnit("PIECE")
                    .build()

            val response = client.upsertPrice(request)
            assertNotNull(response.price.id)
            assertEquals(89.90, response.price.price, 0.001)
            assertEquals("RUB", response.price.currency)
            assertEquals("PIECE", response.price.unit)
            assertEquals(testProduct.id.toString(), response.price.productId)
            assertEquals(testRegion.id.toString(), response.price.regionId)
        }

    @Test
    fun `upsertPrice by service role succeeds and updates existing price`() =
        runTest {
            val client = stubWithAuth(userId = "srv_catalog_crawler", roles = "ROLE_SERVICE")

            val request1 =
                UpsertPriceRequest
                    .newBuilder()
                    .setProductId(testProduct.id.toString())
                    .setRegionId(testRegion.id.toString())
                    .setPrice(95.00)
                    .build()
            val resp1 = client.upsertPrice(request1)

            val request2 =
                UpsertPriceRequest
                    .newBuilder()
                    .setProductId(testProduct.id.toString())
                    .setRegionId(testRegion.id.toString())
                    .setPrice(85.50)
                    .build()
            val resp2 = client.upsertPrice(request2)

            assertEquals(resp1.price.id, resp2.price.id)
            assertEquals(85.50, resp2.price.price, 0.001)
        }

    @Test
    fun `upsertPrice accepts the admin role in the base64 form sent by the gateway`() =
        runTest {
            val roles = Base64.getEncoder().encodeToString("""["ROLE_USER","ROLE_ADMIN"]""".toByteArray())
            val client = stubWithAuth(userId = "usr_admin_gateway", roles = roles)

            val response =
                client.upsertPrice(
                    UpsertPriceRequest
                        .newBuilder()
                        .setProductId(testProduct.id.toString())
                        .setRegionId(testRegion.id.toString())
                        .setPrice(77.00)
                        .build(),
                )

            assertEquals(77.00, response.price.price, 0.001)
        }

    @Test
    fun `an unverified bearer token does not identify the caller`() =
        runTest {
            val encoder = Base64.getUrlEncoder().withoutPadding()
            val forged =
                listOf("""{"alg":"none"}""", """{"sub":"forged","roles":["ROLE_ADMIN"]}""", "signature")
                    .joinToString(".") { encoder.encodeToString(it.toByteArray()) }
            val headers = Metadata()
            headers.put(Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER), "bearer $forged")
            val client = stub.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))

            val exception =
                assertThrowsSuspend<StatusException> {
                    client.upsertPrice(
                        UpsertPriceRequest
                            .newBuilder()
                            .setProductId(testProduct.id.toString())
                            .setRegionId(testRegion.id.toString())
                            .setPrice(1.00)
                            .build(),
                    )
                }

            assertEquals(Status.Code.UNAUTHENTICATED, exception.status.code)
        }

    @Test
    fun `getProduct can be queried without authentication`() =
        runTest {
            val request =
                GetProductRequest
                    .newBuilder()
                    .setProductId(testProduct.id.toString())
                    .build()

            val response = stub.getProduct(request)
            assertEquals(testProduct.id.toString(), response.product.id)
            assertEquals("Овсянка 500г", response.product.name)
            assertEquals("GRAINS", response.product.category)
            assertEquals(350.00, response.product.nutrition.caloriesPer100G, 0.001)
        }

    @Test
    fun `getAveragePrices can be queried without authentication`() =
        runTest {
            val client = stubWithAuth(userId = "admin_user", roles = "ROLE_ADMIN")
            client.upsertPrice(
                UpsertPriceRequest
                    .newBuilder()
                    .setProductId(testProduct.id.toString())
                    .setRegionId(testRegion.id.toString())
                    .setPrice(100.00)
                    .build(),
            )

            val request =
                GetAveragePricesRequest
                    .newBuilder()
                    .addProductIds(testProduct.id.toString())
                    .build()

            val response = stub.getAveragePrices(request)
            assertEquals(1, response.pricesCount)
            val avgPrice = response.getPrices(0)
            assertEquals(testProduct.id.toString(), avgPrice.productId)
            assertEquals(100.00, avgPrice.averagePrice, 0.001)
            assertEquals(1, avgPrice.regionCount)
        }

    @Test
    fun `user can create update publish product and visibility filters private products`() =
        runTest {
            val authorClient = stubWithAuth(userId = "author_user_1", roles = "ROLE_USER")
            val otherClient = stubWithAuth(userId = "other_user_2", roles = "ROLE_USER")

            val createReq =
                CreateProductRequest
                    .newBuilder()
                    .setName("Домашний творог")
                    .setCategory("DAIRY")
                    .setNutrition(
                        NutritionFacts
                            .newBuilder()
                            .setCaloriesPer100G(120.0)
                            .setProteinsPer100G(18.0)
                            .setFatsPer100G(3.0)
                            .setCarbsPer100G(2.0)
                            .build(),
                    ).setVisibility("PRIVATE")
                    .setDescription("Свежий фермерский")
                    .setManufacturer("Ферма")
                    .setCountry("Россия")
                    .setPrice(140.0)
                    .setCurrency("RUB")
                    .setUnit("PACK")
                    .build()
            val created = authorClient.createProduct(createReq).product

            assertEquals("author_user_1", created.authorId)
            assertEquals("PRIVATE", created.visibility)
            assertEquals("Свежий фермерский", created.description)
            assertEquals("Ферма", created.manufacturer)
            assertEquals("Россия", created.country)
            assertEquals(1, created.pricesCount)

            // Author sees private product in search, other user does not
            val authorSearch =
                authorClient.searchProducts(SearchProductsRequest.newBuilder().setQuery("Домашний творог").build())
            assertTrue(authorSearch.productsList.any { it.id == created.id })

            val otherSearchBefore =
                otherClient.searchProducts(SearchProductsRequest.newBuilder().setQuery("Домашний творог").build())
            assertTrue(otherSearchBefore.productsList.none { it.id == created.id })

            // Other user cannot update or publish author's product
            var deniedUpdate: StatusException? = null
            try {
                otherClient.updateProduct(
                    UpdateProductRequest
                        .newBuilder()
                        .setProductId(created.id)
                        .setName("Взлом")
                        .setCategory("DAIRY")
                        .setNutrition(created.nutrition)
                        .build(),
                )
            } catch (e: StatusException) {
                deniedUpdate = e
            }
            assertEquals(Status.Code.PERMISSION_DENIED, deniedUpdate?.status?.code)

            // Author updates and publishes product
            val updateReq =
                UpdateProductRequest
                    .newBuilder()
                    .setProductId(created.id)
                    .setName("Домашний творог 3%")
                    .setCategory("DAIRY")
                    .setNutrition(
                        NutritionFacts
                            .newBuilder()
                            .setCaloriesPer100G(115.0)
                            .setProteinsPer100G(18.5)
                            .setFatsPer100G(3.0)
                            .setCarbsPer100G(2.0)
                            .build(),
                    ).setDescription("Обновлённое описание")
                    .build()
            val updated = authorClient.updateProduct(updateReq).product
            assertEquals("Домашний творог 3%", updated.name)
            assertEquals(115.0, updated.nutrition.caloriesPer100G, 0.001)

            val publishReq =
                PublishProductRequest
                    .newBuilder()
                    .setProductId(created.id)
                    .setVisibility("PUBLIC")
                    .build()
            val published = authorClient.publishProduct(publishReq).product
            assertEquals("PUBLIC", published.visibility)

            val otherSearchAfter =
                otherClient.searchProducts(SearchProductsRequest.newBuilder().setQuery("Домашний творог").build())
            assertTrue(otherSearchAfter.productsList.any { it.id == created.id })
        }

    @Test
    fun `author tags are validated searchable and kept unless replaced`() =
        runTest {
            val author = stubWithAuth("usr_tag_author", "ROLE_USER")

            fun draft(vararg tags: String) =
                CreateProductRequest
                    .newBuilder()
                    .setName("Тофу с отметками")
                    .setCategory("OTHER")
                    .setNutrition(NutritionFacts.newBuilder().setCaloriesPer100G(76.0).setProteinsPer100G(8.0))
                    .addAllTags(tags.toList())
                    .build()
            val rejected = assertThrowsSuspend<StatusException> { author.createProduct(draft("SUPERFOOD")) }
            assertEquals(Status.Code.INVALID_ARGUMENT, rejected.status.code)

            val created = author.createProduct(draft("vegan", "GLUTEN_FREE", "VEGAN")).product
            assertEquals(listOf("GLUTEN_FREE", "VEGAN"), created.tagsList.toList())

            suspend fun search(vararg tags: String) =
                author
                    .searchProducts(
                        SearchProductsRequest
                            .newBuilder()
                            .setQuery("Тофу с отметками")
                            .addAllTags(tags.toList())
                            .build(),
                    ).productsList
            assertEquals(listOf(created.id), search("VEGAN", "GLUTEN_FREE").map { it.id })
            assertEquals(listOf("GLUTEN_FREE", "VEGAN"), search("VEGAN").single().tagsList.toList())
            assertTrue(search("VEGAN", "HALAL").isEmpty())

            val update =
                UpdateProductRequest
                    .newBuilder()
                    .setProductId(created.id)
                    .setName(created.name)
                    .setCategory(created.category)
                    .setNutrition(created.nutrition)
            val untouched = author.updateProduct(update.build()).product
            assertEquals(listOf("GLUTEN_FREE", "VEGAN"), untouched.tagsList.toList())

            val replaced =
                author
                    .updateProduct(update.setTagSelection(TagSelection.newBuilder().addTags("HALAL")).build())
                    .product
            assertEquals(listOf("HALAL"), replaced.tagsList.toList())
            val reloaded = author.getProduct(GetProductRequest.newBuilder().setProductId(created.id).build()).product
            assertEquals(listOf("HALAL"), reloaded.tagsList.toList())
        }

    @Test
    fun `product photo is changed only by its author and stays private with the product`() =
        runTest {
            val author = stubWithAuth("usr_photo_author", "ROLE_USER")
            val stranger = stubWithAuth("usr_photo_stranger", "ROLE_USER")
            val product =
                author
                    .createProduct(
                        CreateProductRequest
                            .newBuilder()
                            .setName("Продукт с фото")
                            .setNutrition(NutritionFacts.newBuilder().setCaloriesPer100G(50.0).setCarbsPer100G(12.0))
                            .build(),
                    ).product
            val upload =
                SetProductImageRequest
                    .newBuilder()
                    .setProductId(product.id)
                    .setContent(samplePhoto())
                    .build()

            val denied = assertThrowsSuspend<StatusException> { stranger.setProductImage(upload) }
            assertEquals(Status.Code.PERMISSION_DENIED, denied.status.code)
            val invalid =
                assertThrowsSuspend<StatusException> {
                    author.setProductImage(upload.toBuilder().setContent(ByteString.copyFromUtf8("text")).build())
                }
            assertEquals(Status.Code.INVALID_ARGUMENT, invalid.status.code)

            val imageId = author.setProductImage(upload).product.imageId
            assertTrue(imageId.isNotBlank())
            assertEquals(imageId, author.setProductImage(upload).product.imageId)
            val request = GetProductImageRequest.newBuilder().setImageId(imageId).build()
            assertEquals("image/jpeg", author.getProductImage(request).contentType)
            val hidden = assertThrowsSuspend<StatusException> { stranger.getProductImage(request) }
            assertEquals(Status.Code.NOT_FOUND, hidden.status.code)

            author.publishProduct(
                PublishProductRequest
                    .newBuilder()
                    .setProductId(product.id)
                    .setVisibility("PUBLIC")
                    .build(),
            )
            assertTrue(stranger.getProductImage(request).content.size() > 0)
            val reloaded = stranger.getProduct(GetProductRequest.newBuilder().setProductId(product.id).build()).product
            assertEquals(imageId, reloaded.imageId)

            val removed = author.setProductImage(upload.toBuilder().clearContent().build()).product
            assertEquals("", removed.imageId)
        }

    @Test
    fun `empty cards are refused and publications are limited per day`() =
        runTest {
            val author = stubWithAuth("usr_publisher", "ROLE_USER")

            fun draft(
                name: String,
                calories: Double,
                visibility: String = "PUBLIC",
            ) = CreateProductRequest
                .newBuilder()
                .setName(name)
                .setVisibility(visibility)
                .setNutrition(NutritionFacts.newBuilder().setCaloriesPer100G(calories).setCarbsPer100G(12.0))
                .build()

            val empty =
                CreateProductRequest
                    .newBuilder()
                    .setName("Пустышка")
                    .setVisibility("PUBLIC")
                    .setNutrition(NutritionFacts.getDefaultInstance())
                    .build()
            val refused = assertThrowsSuspend<StatusException> { author.createProduct(empty) }
            assertEquals(Status.Code.INVALID_ARGUMENT, refused.status.code)
            // The same card stays available to its author and cannot be published later either.
            val private = author.createProduct(empty.toBuilder().setVisibility("PRIVATE").build()).product
            val publish =
                PublishProductRequest
                    .newBuilder()
                    .setProductId(private.id)
                    .setVisibility("PUBLIC")
                    .build()
            assertEquals(
                Status.Code.INVALID_ARGUMENT,
                assertThrowsSuspend<StatusException> { author.publishProduct(publish) }.status.code,
            )

            repeat(PublicationRules.DAILY_LIMIT) { author.createProduct(draft("Компот $it", 48.0)) }
            val limited = assertThrowsSuspend<StatusException> { author.createProduct(draft("Лишний компот", 48.0)) }
            assertEquals(Status.Code.RESOURCE_EXHAUSTED, limited.status.code)
        }

    @Test
    fun `ordinary profile stops at the published limit while a trusted one goes on`() =
        runTest {
            val user = "usr_many_products"
            val ordinary = stubWithAuth(user, "ROLE_USER")

            fun draft(
                name: String,
                visibility: String,
            ) = CreateProductRequest
                .newBuilder()
                .setName(name)
                .setVisibility(visibility)
                .setNutrition(NutritionFacts.newBuilder().setCaloriesPer100G(48.0).setCarbsPer100G(12.0))
                .build()

            repeat(PublicationRules.UNTRUSTED_LIMIT) { ordinary.createProduct(draft("Напиток $it", "PUBLIC")) }
            val extra = ordinary.createProduct(draft("Ещё напиток", "PRIVATE")).product
            val publish =
                PublishProductRequest
                    .newBuilder()
                    .setProductId(extra.id)
                    .setVisibility("PUBLIC")
                    .build()

            val limited = assertThrowsSuspend<StatusException> { ordinary.publishProduct(publish) }
            assertTrue(requireNotNull(limited.status.description).contains("доверенный профиль"))

            // The daily limit still holds for a trusted author, so the old publications are moved to the past.
            jdbc.update("update products set published_at = now() - interval '2 days' where author_id = ?", user)
            stubWithAuth(user, "ROLE_TRUSTED_AUTHOR").publishProduct(publish)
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
