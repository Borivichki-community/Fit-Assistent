package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.catalog.v1.CreateProductRequest
import com.budgetntr.proto.catalog.v1.CreateProductResponse
import com.budgetntr.proto.catalog.v1.GetAveragePricesRequest
import com.budgetntr.proto.catalog.v1.GetAveragePricesResponse
import com.budgetntr.proto.catalog.v1.GetProductRequest
import com.budgetntr.proto.catalog.v1.GetProductResponse
import com.budgetntr.proto.catalog.v1.ListRegionsRequest
import com.budgetntr.proto.catalog.v1.ListRegionsResponse
import com.budgetntr.proto.catalog.v1.PublishProductRequest
import com.budgetntr.proto.catalog.v1.PublishProductResponse
import com.budgetntr.proto.catalog.v1.SearchProductsRequest
import com.budgetntr.proto.catalog.v1.SearchProductsResponse
import com.budgetntr.proto.catalog.v1.UpdateProductRequest
import com.budgetntr.proto.catalog.v1.UpdateProductResponse
import dev.andre.nutritionist.data.mapper.CatalogDtoMapper.toCreateProductRequest
import dev.andre.nutritionist.data.mapper.CatalogDtoMapper.toDomain
import dev.andre.nutritionist.data.mapper.CatalogDtoMapper.toUpdateProductRequest
import dev.andre.nutritionist.data.remote.CatalogRemoteDataSource
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.DefaultRegions
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Region
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.coroutines.withContext

interface CatalogGrpcServiceClient {
    suspend fun searchProducts(request: SearchProductsRequest): SearchProductsResponse
    suspend fun getProduct(request: GetProductRequest): GetProductResponse
    suspend fun getAveragePrices(request: GetAveragePricesRequest): GetAveragePricesResponse
    suspend fun createProduct(request: CreateProductRequest): CreateProductResponse
    suspend fun updateProduct(request: UpdateProductRequest): UpdateProductResponse
    suspend fun publishProduct(request: PublishProductRequest): PublishProductResponse
    suspend fun listRegions(request: ListRegionsRequest): ListRegionsResponse = ListRegionsResponse()
}

class CatalogGrpcRemoteDataSource(
    private val client: CatalogGrpcServiceClient,
    private val dispatchers: CoroutineDispatchers,
) : CatalogRemoteDataSource {

    override suspend fun searchProducts(
        query: String,
        category: String,
        minCalories: Double?,
        maxCalories: Double?,
        minProteins: Double?,
        maxProteins: Double?,
        regionId: RegionId?,
        pageSize: Int,
        pageToken: String,
        minFats: Double?,
        maxFats: Double?,
        minCarbs: Double?,
        maxCarbs: Double?,
        source: CatalogSearchSource,
        authorId: UserId?,
        tags: Set<DietTag>,
    ): Result<Pair<List<Product>, String>> = withContext(dispatchers.io) {
        runCatching {
            val request = SearchProductsRequest(
                query = query,
                category = category,
                minCalories = minCalories,
                maxCalories = maxCalories,
                minProteins = minProteins,
                maxProteins = maxProteins,
                regionId = regionId?.raw,
                pageSize = pageSize,
                pageToken = pageToken,
            minFats = minFats,
            maxFats = maxFats,
            minCarbs = minCarbs,
            maxCarbs = maxCarbs,
            source = source.wireValue,
            authorId = authorId?.raw,
                tags = DietTag.codes(tags),
            )
            val response = client.searchProducts(request)
            val products = response.products.map { it.toDomain() }
            Pair(products, response.nextPageToken)
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }

    override suspend fun getProduct(id: ProductId, regionId: RegionId?): Result<Product> =
        withContext(dispatchers.io) {
            runCatching {
                val request = GetProductRequest(
                    productId = id.raw,
                    regionId = regionId?.raw,
                )
                val response = client.getProduct(request)
                response.product.toDomain()
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        }

    override suspend fun getAveragePrices(
        productIds: List<ProductId>,
        regionId: RegionId?,
    ): Result<Map<ProductId, Money>> = withContext(dispatchers.io) {
        runCatching {
            val request = GetAveragePricesRequest(
                productIds = productIds.map { it.raw },
                regionId = regionId?.raw,
            )
            val response = client.getAveragePrices(request)
            response.prices.associate { item ->
                ProductId(item.productId) to Money.fromRubles(item.averagePrice)
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }

    override suspend fun getAveragePriceItems(
        productIds: List<ProductId>,
        regionId: RegionId?,
    ): Result<Map<ProductId, Price>> = withContext(dispatchers.io) {
        runCatching {
            val request = GetAveragePricesRequest(
                productIds = productIds.map { it.raw },
                regionId = regionId?.raw,
            )
            val response = client.getAveragePrices(request)
            response.prices.associate { item ->
                ProductId(item.productId) to Price(
                    amount = Money.fromRubles(item.averagePrice),
                    unit = item.unit.ifBlank { "KG" },
                )
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }

    override suspend fun listRegions(): Result<List<Region>> = withContext(dispatchers.io) {
        runCatching {
            val response = client.listRegions(ListRegionsRequest())
            response.regions
                .map { Region(id = RegionId(it.id), name = it.name) }
                .ifEmpty { DefaultRegions.ALL }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }

    override suspend fun createProduct(
        product: Product,
        priceRubles: Double?,
        unit: String,
        regionId: RegionId?,
    ): Result<Product> = withContext(dispatchers.io) {
        runCatching {
            val request = product.toCreateProductRequest(priceRubles, unit, regionId)
            client.createProduct(request).product.toDomain()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }

    override suspend fun updateProduct(
        product: Product,
        priceRubles: Double?,
        unit: String,
        regionId: RegionId?,
    ): Result<Product> = withContext(dispatchers.io) {
        runCatching {
            val request = product.toUpdateProductRequest(priceRubles, unit, regionId)
            client.updateProduct(request).product.toDomain()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }

    override suspend fun publishProduct(
        productId: ProductId,
        visibility: ContentVisibility,
    ): Result<Product> = withContext(dispatchers.io) {
        runCatching {
            val request = PublishProductRequest(
                productId = productId.raw,
                visibility = when (visibility) {
                    ContentVisibility.PUBLIC -> "PUBLIC"
                    ContentVisibility.LINK_ONLY -> "LINK_ONLY"
                    ContentVisibility.PRIVATE,
                    ContentVisibility.UNSPECIFIED,
                    -> "PRIVATE"
                },
            )
            client.publishProduct(request).product.toDomain()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }
}
