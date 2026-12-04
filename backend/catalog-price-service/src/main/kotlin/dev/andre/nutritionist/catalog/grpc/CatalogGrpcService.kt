package dev.andre.nutritionist.catalog.grpc

import com.budgetntr.proto.catalog.v1.AveragePriceItem
import com.budgetntr.proto.catalog.v1.CardMarkKind
import com.budgetntr.proto.catalog.v1.CatalogServiceGrpcKt
import com.budgetntr.proto.catalog.v1.CreateProductRequest
import com.budgetntr.proto.catalog.v1.CreateProductResponse
import com.budgetntr.proto.catalog.v1.GetAveragePricesRequest
import com.budgetntr.proto.catalog.v1.GetAveragePricesResponse
import com.budgetntr.proto.catalog.v1.GetProductImageRequest
import com.budgetntr.proto.catalog.v1.GetProductImageResponse
import com.budgetntr.proto.catalog.v1.GetProductRequest
import com.budgetntr.proto.catalog.v1.GetProductResponse
import com.budgetntr.proto.catalog.v1.ListRegionsRequest
import com.budgetntr.proto.catalog.v1.ListRegionsResponse
import com.budgetntr.proto.catalog.v1.ProductItem
import com.budgetntr.proto.catalog.v1.PublishProductRequest
import com.budgetntr.proto.catalog.v1.PublishProductResponse
import com.budgetntr.proto.catalog.v1.RegionItem
import com.budgetntr.proto.catalog.v1.SearchProductsRequest
import com.budgetntr.proto.catalog.v1.SearchProductsResponse
import com.budgetntr.proto.catalog.v1.SetProductImageRequest
import com.budgetntr.proto.catalog.v1.SetProductImageResponse
import com.budgetntr.proto.catalog.v1.SetProductMarkRequest
import com.budgetntr.proto.catalog.v1.SetProductMarkResponse
import com.budgetntr.proto.catalog.v1.UpdateProductRequest
import com.budgetntr.proto.catalog.v1.UpdateProductResponse
import com.budgetntr.proto.catalog.v1.UpsertPriceRequest
import com.budgetntr.proto.catalog.v1.UpsertPriceResponse
import com.google.protobuf.ByteString
import dev.andre.nutritionist.catalog.cache.CatalogCacheService
import dev.andre.nutritionist.catalog.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.catalog.coroutines.DefaultCoroutineDispatchers
import dev.andre.nutritionist.catalog.grpc.mapper.toProto
import dev.andre.nutritionist.catalog.grpc.security.currentAuthContext
import dev.andre.nutritionist.catalog.persistence.repository.CatalogSourceFilter
import dev.andre.nutritionist.catalog.persistence.repository.ProductSearchCriteria
import dev.andre.nutritionist.catalog.service.CardMark
import dev.andre.nutritionist.catalog.service.CardMarkService
import dev.andre.nutritionist.catalog.service.CatalogService
import dev.andre.nutritionist.catalog.service.DietaryTags
import dev.andre.nutritionist.catalog.service.ProductImageService
import dev.andre.nutritionist.media.ImageSanitizer
import io.grpc.Status
import io.grpc.kotlin.GrpcContextElement
import kotlinx.coroutines.slf4j.MDCContext
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import org.springframework.grpc.server.service.GrpcService
import java.math.BigDecimal
import java.util.UUID

private const val MAX_PIECE_GRAMS = 5000.0

@GrpcService
class CatalogGrpcService(
    private val catalogService: CatalogService,
    private val dispatchers: CoroutineDispatchers = DefaultCoroutineDispatchers(),
    private val catalogCacheService: CatalogCacheService? = null,
    private val productImageService: ProductImageService? = null,
    private val cardMarkService: CardMarkService? = null,
) : CatalogServiceGrpcKt.CatalogServiceCoroutineImplBase() {
    private val logger = LoggerFactory.getLogger(CatalogGrpcService::class.java)

    override suspend fun getProduct(request: GetProductRequest): GetProductResponse {
        val productId =
            try {
                UUID.fromString(request.productId)
            } catch (_: IllegalArgumentException) {
                throw Status.INVALID_ARGUMENT
                    .withDescription("Invalid productId format: ${request.productId}")
                    .asException()
            }

        val regionId =
            if (request.hasRegionId() && request.regionId.isNotBlank()) {
                try {
                    UUID.fromString(request.regionId)
                } catch (_: IllegalArgumentException) {
                    throw Status.INVALID_ARGUMENT
                        .withDescription("Invalid regionId format: ${request.regionId}")
                        .asException()
                }
            } else {
                null
            }

        val auth = currentAuthContext()
        val userId = auth.userId ?: "anonymous"

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to userId))) {
            logger.info("getProduct called: productId={}, regionId={}", productId, regionId)
            val cachedBytes = catalogCacheService?.getProduct(productId, regionId)
            val cachedProto = cachedBytes?.let { ProductItem.parseFrom(it) }
            if (cachedProto != null &&
                (
                    cachedProto.visibility == "PUBLIC" ||
                        cachedProto.visibility.isBlank() ||
                        auth.isAdmin ||
                        cachedProto.authorId == auth.userId
                )
            ) {
                GetProductResponse.newBuilder().setProduct(cachedProto).build()
            } else {
                val product = catalogService.getProductWithPrices(productId)
                if (product.visibility == "PRIVATE" && !auth.isAdmin && product.authorId != auth.userId) {
                    throw Status.PERMISSION_DENIED
                        .withDescription("Access denied to private product $productId")
                        .asException()
                }
                val proto = product.toProto(regionId)
                if (product.visibility == "PUBLIC") {
                    catalogCacheService?.putProduct(productId, regionId, proto.toByteArray())
                }
                GetProductResponse
                    .newBuilder()
                    .setProduct(proto)
                    .build()
            }
        }
    }

    override suspend fun getAveragePrices(request: GetAveragePricesRequest): GetAveragePricesResponse {
        val productIds =
            request.productIdsList.mapNotNull { idStr ->
                try {
                    UUID.fromString(idStr)
                } catch (_: IllegalArgumentException) {
                    null
                }
            }

        val regionId =
            if (request.hasRegionId() && request.regionId.isNotBlank()) {
                try {
                    UUID.fromString(request.regionId)
                } catch (_: IllegalArgumentException) {
                    null
                }
            } else {
                null
            }

        val auth = currentAuthContext()
        val userId = auth.userId ?: "anonymous"

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to userId))) {
            val cachedBytes = catalogCacheService?.getAveragePrices(productIds, regionId)
            if (cachedBytes != null) {
                GetAveragePricesResponse.parseFrom(cachedBytes)
            } else {
                val results = catalogService.getAveragePrices(productIds, regionId)
                val items =
                    results.map {
                        AveragePriceItem
                            .newBuilder()
                            .setProductId(it.productId.toString())
                            .setAveragePrice(it.averagePrice.toDouble())
                            .setCurrency(it.currency)
                            .setRegionCount(it.regionCount)
                            .setUnit(it.unit)
                            .build()
                    }
                val response =
                    GetAveragePricesResponse
                        .newBuilder()
                        .addAllPrices(items)
                        .build()
                catalogCacheService?.putAveragePrices(
                    productIds,
                    regionId,
                    response.toByteArray(),
                )
                response
            }
        }
    }

    override suspend fun upsertPrice(request: UpsertPriceRequest): UpsertPriceResponse {
        checkAdminOrServiceAccess()

        val productId =
            try {
                UUID.fromString(request.productId)
            } catch (_: IllegalArgumentException) {
                throw Status.INVALID_ARGUMENT
                    .withDescription("Invalid productId format: ${request.productId}")
                    .asException()
            }

        val regionId =
            try {
                UUID.fromString(request.regionId)
            } catch (_: IllegalArgumentException) {
                throw Status.INVALID_ARGUMENT
                    .withDescription("Invalid regionId format: ${request.regionId}")
                    .asException()
            }

        if (request.price <= 0.0) {
            throw Status.INVALID_ARGUMENT
                .withDescription("Price must be positive, got: ${request.price}")
                .asException()
        }

        val auth = currentAuthContext()
        val userId = auth.userId ?: "unknown"

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to userId))) {
            logger.info(
                "upsertPrice called by userId={}: productId={}, regionId={}, price={}",
                userId,
                productId,
                regionId,
                request.price,
            )

            val priceEntity =
                catalogService.upsertRegionalPrice(
                    productId = productId,
                    regionId = regionId,
                    price = BigDecimal.valueOf(request.price),
                    currency = request.currency.ifBlank { "RUB" },
                    unit = request.unit.ifBlank { "PIECE" },
                )

            catalogCacheService?.evictProduct(productId)

            UpsertPriceResponse
                .newBuilder()
                .setPrice(priceEntity.toProto())
                .build()
        }
    }

    override suspend fun searchProducts(request: SearchProductsRequest): SearchProductsResponse {
        val regionId =
            if (request.hasRegionId() && request.regionId.isNotBlank()) {
                try {
                    UUID.fromString(request.regionId)
                } catch (_: IllegalArgumentException) {
                    null
                }
            } else {
                null
            }

        val auth = currentAuthContext()
        val userId = auth.userId ?: "anonymous"

        val criteria =
            ProductSearchCriteria(
                query = request.query.takeIf { it.isNotBlank() },
                category = request.category.takeIf { it.isNotBlank() },
                minCalories = if (request.hasMinCalories()) BigDecimal.valueOf(request.minCalories) else null,
                maxCalories = if (request.hasMaxCalories()) BigDecimal.valueOf(request.maxCalories) else null,
                minProteins = if (request.hasMinProteins()) BigDecimal.valueOf(request.minProteins) else null,
                maxProteins = if (request.hasMaxProteins()) BigDecimal.valueOf(request.maxProteins) else null,
                pageSize = if (request.pageSize > 0) request.pageSize else 20,
                pageToken = request.pageToken.takeIf { it.isNotBlank() },
                sortBy = if (request.hasSortBy() && request.sortBy.isNotBlank()) request.sortBy else "name",
                currentUserId = auth.userId,
                includeAllForAdmin = auth.isAdmin,
                authorId = if (request.hasAuthorId()) request.authorId.takeIf { it.isNotBlank() } else null,
                tags = parseTags(request.tagsList),
                minFats = if (request.hasMinFats()) BigDecimal.valueOf(request.minFats) else null,
                maxFats = if (request.hasMaxFats()) BigDecimal.valueOf(request.maxFats) else null,
                minCarbs = if (request.hasMinCarbs()) BigDecimal.valueOf(request.minCarbs) else null,
                maxCarbs = if (request.hasMaxCarbs()) BigDecimal.valueOf(request.maxCarbs) else null,
                source =
                    when (request.source) {
                        com.budgetntr.proto.catalog.v1.CatalogSourceFilter.CATALOG_SOURCE_FILTER_SYSTEM -> CatalogSourceFilter.SYSTEM

                        com.budgetntr.proto.catalog.v1.CatalogSourceFilter.CATALOG_SOURCE_FILTER_MINE -> CatalogSourceFilter.MINE

                        com.budgetntr.proto.catalog.v1.CatalogSourceFilter.CATALOG_SOURCE_FILTER_COMMUNITY -> CatalogSourceFilter.COMMUNITY

                        com.budgetntr.proto.catalog.v1.CatalogSourceFilter.CATALOG_SOURCE_FILTER_UNSPECIFIED,
                        com.budgetntr.proto.catalog.v1.CatalogSourceFilter.UNRECOGNIZED,
                        -> CatalogSourceFilter.ALL
                    },
            )

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to userId))) {
            val result = catalogService.searchProducts(criteria)
            val items = result.items.map { it.toProto(regionId) }
            SearchProductsResponse
                .newBuilder()
                .addAllProducts(items)
                .setNextPageToken(result.nextPageToken)
                .build()
        }
    }

    override suspend fun createProduct(request: CreateProductRequest): CreateProductResponse {
        val auth = requireAuthenticatedUser()
        val callerUserId = requireNotNull(auth.userId)
        val regionId = parseOptionalUuid(request.regionId, "regionId")
        validateProductInputs(
            name = request.name,
            calories = request.nutrition.caloriesPer100G,
            proteins = request.nutrition.proteinsPer100G,
            fats = request.nutrition.fatsPer100G,
            carbs = request.nutrition.carbsPer100G,
        )
        val visibility = normalizeVisibility(request.visibility, defaultVisibility = "PRIVATE")
        val tags = parseTags(request.tagsList)
        val requestedId = parseOptionalUuid(request.productId, "productId")
        val originId = parseOptionalUuid(request.originProductId, "originProductId")

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to callerUserId))) {
            logger.info("createProduct called by userId={}, name={}, visibility={}", callerUserId, request.name, visibility)
            val product =
                try {
                    catalogService.createUserProduct(
                        authorId = callerUserId,
                        isTrusted = auth.isTrustedAuthor,
                        name = request.name,
                        barcode = request.barcode,
                        category = request.category,
                        caloriesPer100g = BigDecimal.valueOf(request.nutrition.caloriesPer100G),
                        proteinsPer100g = BigDecimal.valueOf(request.nutrition.proteinsPer100G),
                        fatsPer100g = BigDecimal.valueOf(request.nutrition.fatsPer100G),
                        carbsPer100g = BigDecimal.valueOf(request.nutrition.carbsPer100G),
                        visibility = visibility,
                        description = request.description,
                        manufacturer = request.manufacturer,
                        country = request.country,
                        shelfLife = request.shelfLife,
                        storageConditions = request.storageConditions,
                        price = if (request.hasPrice()) BigDecimal.valueOf(request.price) else null,
                        currency = request.currency,
                        unit = request.unit,
                        regionId = regionId,
                        tags = tags,
                        productId = requestedId,
                        originId = originId,
                        pieceWeightGrams = pieceWeight(request.hasPieceWeightGrams(), request.pieceWeightGrams),
                    )
                } catch (ex: SecurityException) {
                    throw Status.PERMISSION_DENIED.withDescription(ex.message).asException()
                }
            catalogCacheService?.evictProduct(product.id)
            CreateProductResponse.newBuilder().setProduct(product.toProto(regionId)).build()
        }
    }

    /** null — поле не прислано; ноль означает, что продукт больше не считают штуками. */
    private fun pieceWeight(
        isSent: Boolean,
        grams: Double,
    ): BigDecimal? {
        if (!isSent) return null
        require(grams.isFinite() && grams >= 0.0 && grams <= MAX_PIECE_GRAMS) {
            "pieceWeightGrams must be between 0 and $MAX_PIECE_GRAMS"
        }
        return BigDecimal.valueOf(grams)
    }

    override suspend fun updateProduct(request: UpdateProductRequest): UpdateProductResponse {
        val auth = requireAuthenticatedUser()
        val callerUserId = requireNotNull(auth.userId)
        val productId = parseRequiredUuid(request.productId, "productId")
        val regionId = parseOptionalUuid(request.regionId, "regionId")
        validateProductInputs(
            name = request.name,
            calories = request.nutrition.caloriesPer100G,
            proteins = request.nutrition.proteinsPer100G,
            fats = request.nutrition.fatsPer100G,
            carbs = request.nutrition.carbsPer100G,
        )
        val visibility =
            request.visibility.trim().takeIf { it.isNotEmpty() }?.let {
                normalizeVisibility(it, defaultVisibility = "PRIVATE")
            }
        val tags = if (request.hasTagSelection()) parseTags(request.tagSelection.tagsList) else null

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to callerUserId))) {
            logger.info("updateProduct called by userId={}, productId={}", callerUserId, productId)
            val product =
                try {
                    catalogService.updateUserProduct(
                        productId = productId,
                        callerUserId = callerUserId,
                        isAdmin = auth.isAdmin,
                        isTrusted = auth.isTrustedAuthor,
                        name = request.name,
                        barcode = request.barcode,
                        category = request.category,
                        caloriesPer100g = BigDecimal.valueOf(request.nutrition.caloriesPer100G),
                        proteinsPer100g = BigDecimal.valueOf(request.nutrition.proteinsPer100G),
                        fatsPer100g = BigDecimal.valueOf(request.nutrition.fatsPer100G),
                        carbsPer100g = BigDecimal.valueOf(request.nutrition.carbsPer100G),
                        visibility = visibility,
                        description = request.description,
                        manufacturer = request.manufacturer,
                        country = request.country,
                        shelfLife = request.shelfLife,
                        storageConditions = request.storageConditions,
                        price = if (request.hasPrice()) BigDecimal.valueOf(request.price) else null,
                        currency = request.currency,
                        unit = request.unit,
                        regionId = regionId,
                        tags = tags,
                        pieceWeightGrams = pieceWeight(request.hasPieceWeightGrams(), request.pieceWeightGrams),
                    )
                } catch (ex: SecurityException) {
                    throw Status.PERMISSION_DENIED.withDescription(ex.message).asException()
                }
            catalogCacheService?.evictProduct(productId)
            UpdateProductResponse.newBuilder().setProduct(product.toProto(regionId)).build()
        }
    }

    override suspend fun publishProduct(request: PublishProductRequest): PublishProductResponse {
        val auth = requireAuthenticatedUser()
        val callerUserId = requireNotNull(auth.userId)
        val productId = parseRequiredUuid(request.productId, "productId")
        val visibility = normalizeVisibility(request.visibility, defaultVisibility = "PUBLIC")

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to callerUserId))) {
            logger.info("publishProduct called by userId={}, productId={}, visibility={}", callerUserId, productId, visibility)
            val product =
                try {
                    catalogService.publishUserProduct(
                        productId = productId,
                        callerUserId = callerUserId,
                        isAdmin = auth.isAdmin,
                        isTrusted = auth.isTrustedAuthor,
                        visibility = visibility,
                    )
                } catch (ex: SecurityException) {
                    throw Status.PERMISSION_DENIED.withDescription(ex.message).asException()
                }
            catalogCacheService?.evictProduct(productId)
            PublishProductResponse.newBuilder().setProduct(product.toProto()).build()
        }
    }

    override suspend fun setProductMark(request: SetProductMarkRequest): SetProductMarkResponse {
        val auth = requireAuthenticatedUser()
        val callerUserId = requireNotNull(auth.userId)
        val productId = parseRequiredUuid(request.productId, "productId")
        val mark =
            when (request.kind) {
                CardMarkKind.CARD_MARK_KIND_LIKE -> CardMark.LIKE

                CardMarkKind.CARD_MARK_KIND_COPY -> CardMark.COPY

                CardMarkKind.CARD_MARK_KIND_UNSPECIFIED,
                CardMarkKind.UNRECOGNIZED,
                -> throw Status.INVALID_ARGUMENT.withDescription("Mark kind is required").asException()
            }

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to callerUserId))) {
            val service =
                cardMarkService ?: throw Status.UNIMPLEMENTED.withDescription("Marks are not available").asException()
            val counts =
                try {
                    service.setMark(productId, callerUserId, mark, request.active)
                } catch (ex: SecurityException) {
                    throw Status.PERMISSION_DENIED.withDescription(ex.message).asException()
                }
            catalogCacheService?.evictProduct(productId)
            SetProductMarkResponse
                .newBuilder()
                .setLikesCount(counts.likes)
                .setCopiesCount(counts.copies)
                .build()
        }
    }

    private fun requireAuthenticatedUser() =
        currentAuthContext().also { auth ->
            if (!auth.isAuthenticated || auth.userId.isNullOrBlank()) {
                throw Status.UNAUTHENTICATED
                    .withDescription("Authentication required")
                    .asException()
            }
        }

    private fun parseRequiredUuid(
        raw: String,
        fieldName: String,
    ): UUID =
        try {
            UUID.fromString(raw)
        } catch (_: IllegalArgumentException) {
            throw Status.INVALID_ARGUMENT
                .withDescription("Invalid $fieldName format: $raw")
                .asException()
        }

    override suspend fun listRegions(request: ListRegionsRequest): ListRegionsResponse {
        val auth = currentAuthContext()
        val userId = auth.userId ?: "anonymous"
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to userId))) {
            val regions =
                catalogService
                    .getActiveRegions()
                    .sortedBy { it.name }
                    .map { region ->
                        RegionItem
                            .newBuilder()
                            .setId(region.id.toString())
                            .setName(region.name)
                            .build()
                    }
            ListRegionsResponse
                .newBuilder()
                .addAllRegions(regions)
                .build()
        }
    }

    private fun parseOptionalUuid(
        raw: String,
        fieldName: String,
    ): UUID? {
        if (raw.isBlank()) return null
        return parseRequiredUuid(raw, fieldName)
    }

    private fun validateProductInputs(
        name: String,
        calories: Double,
        proteins: Double,
        fats: Double,
        carbs: Double,
    ) {
        if (name.isBlank()) {
            throw Status.INVALID_ARGUMENT
                .withDescription("Product name must not be blank")
                .asException()
        }
        if (calories < 0.0 || proteins < 0.0 || fats < 0.0 || carbs < 0.0) {
            throw Status.INVALID_ARGUMENT
                .withDescription("Nutrition values per 100g must be non-negative")
                .asException()
        }
    }

    override suspend fun setProductImage(request: SetProductImageRequest): SetProductImageResponse {
        val auth = requireAuthenticatedUser()
        val callerUserId = requireNotNull(auth.userId)
        val productId = parseRequiredUuid(request.productId, "productId")
        val content = request.content.toByteArray()

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to callerUserId))) {
            logger.info("setProductImage called: productId={}, bytes={}", productId, content.size)
            val image =
                content.takeIf { it.isNotEmpty() }?.let {
                    try {
                        ImageSanitizer.sanitize(it)
                    } catch (ex: IllegalArgumentException) {
                        throw Status.INVALID_ARGUMENT.withDescription(ex.message).asException()
                    }
                }
            val product =
                try {
                    requireImages().setImage(productId, image, callerUserId, auth.isAdmin)
                } catch (ex: SecurityException) {
                    throw Status.PERMISSION_DENIED.withDescription(ex.message).asException()
                }
            catalogCacheService?.evictProduct(productId)
            SetProductImageResponse.newBuilder().setProduct(product.toProto()).build()
        }
    }

    override suspend fun getProductImage(request: GetProductImageRequest): GetProductImageResponse {
        val imageId = parseRequiredUuid(request.imageId, "imageId")
        val auth = currentAuthContext()
        val userId = auth.userId ?: "anonymous"

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to userId))) {
            val content = requireImages().getContent(imageId, auth.userId, auth.isAdmin)
            GetProductImageResponse
                .newBuilder()
                .setContent(ByteString.copyFrom(content))
                .setContentType(ImageSanitizer.CONTENT_TYPE)
                .build()
        }
    }

    private fun requireImages(): ProductImageService = checkNotNull(productImageService) { "Product images are not configured" }

    private fun parseTags(raw: List<String>): Set<String> =
        try {
            DietaryTags.parse(raw)
        } catch (ex: IllegalArgumentException) {
            throw Status.INVALID_ARGUMENT.withDescription(ex.message).asException()
        }

    private fun normalizeVisibility(
        raw: String,
        defaultVisibility: String,
    ): String {
        val candidate = raw.trim().uppercase().ifBlank { defaultVisibility }
        if (candidate !in setOf("PRIVATE", "PUBLIC", "LINK_ONLY")) {
            throw Status.INVALID_ARGUMENT
                .withDescription("Unsupported visibility: $raw")
                .asException()
        }
        return candidate
    }

    private fun checkAdminOrServiceAccess() {
        val auth = currentAuthContext()
        if (!auth.isAuthenticated || auth.userId.isNullOrBlank()) {
            throw Status.UNAUTHENTICATED
                .withDescription("Authentication required")
                .asException()
        }
        if (!auth.isAdmin) {
            throw Status.PERMISSION_DENIED
                .withDescription("Access denied: only ADMIN or SERVICE role can update prices")
                .asException()
        }
    }
}
