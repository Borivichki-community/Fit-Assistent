package dev.andre.nutritionist.fake

import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.data.remote.CatalogRemoteDataSource
import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.RegionalPrice
import kotlinx.coroutines.delay

class FakeCatalogRemoteDataSource : CatalogRemoteDataSource {

    // mutable by design: test control
    val products = mutableMapOf<ProductId, Product>()
    val averagePrices = mutableMapOf<ProductId, Money>()
    var shouldFail: Throwable? = null
    var answerDelayMillis = 0L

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
    ): Result<Pair<List<Product>, String>> {
        shouldFail?.let { return Result.failure(it) }
        val filtered = products.values.filter { product ->
            (query.isBlank() || product.name.contains(query, ignoreCase = true)) &&
                (category.isBlank() || product.category.equals(category, ignoreCase = true)) &&
                product.tags.containsAll(tags)
        }
        return Result.success(filtered to "")
    }

    override suspend fun getProduct(id: ProductId, regionId: RegionId?): Result<Product> {
        shouldFail?.let { return Result.failure(it) }
        val product = products[id] ?: return Result.failure(NoSuchElementException("Not found: ${id.raw}"))
        return Result.success(product)
    }

    override suspend fun getAveragePrices(
        productIds: List<ProductId>,
        regionId: RegionId?,
    ): Result<Map<ProductId, Money>> {
        shouldFail?.let { return Result.failure(it) }
        return Result.success(
            productIds.mapNotNull { id -> averagePrices[id]?.let { id to it } }.toMap(),
        )
    }

    override suspend fun createProduct(
        product: Product,
        priceRubles: Double?,
        unit: String,
        regionId: RegionId?,
    ): Result<Product> {
        delay(answerDelayMillis)
        shouldFail?.let { return Result.failure(it) }
        val assignedId = if (product.id.raw.isBlank()) ProductId("created-${products.size + 1}") else product.id
        val prices = priceRubles?.let {
            listOf(
                RegionalPrice(
                    id = "price-${assignedId.raw}",
                    productId = assignedId,
                    regionId = regionId ?: RegionId("reg-default"),
                    price = Price(amount = Money.fromRubles(it), unit = unit),
                ),
            )
        } ?: product.prices
        val saved = product.copy(id = assignedId, prices = prices)
        products[assignedId] = saved
        return Result.success(saved)
    }

    override suspend fun updateProduct(
        product: Product,
        priceRubles: Double?,
        unit: String,
        regionId: RegionId?,
    ): Result<Product> {
        shouldFail?.let { return Result.failure(it) }
        val prices = priceRubles?.let {
            listOf(
                RegionalPrice(
                    id = "price-${product.id.raw}",
                    productId = product.id,
                    regionId = regionId ?: RegionId("reg-default"),
                    price = Price(amount = Money.fromRubles(it), unit = unit),
                ),
            )
        } ?: product.prices
        val updated = product.copy(prices = prices)
        products[product.id] = updated
        return Result.success(updated)
    }

    override suspend fun publishProduct(
        productId: ProductId,
        visibility: ContentVisibility,
    ): Result<Product> {
        shouldFail?.let { return Result.failure(it) }
        val existing = products[productId] ?: return Result.failure(NoSuchElementException("Not found: ${productId.raw}"))
        val published = existing.copy(visibility = visibility)
        products[productId] = published
        return Result.success(published)
    }

    fun reset() {
        products.clear()
        averagePrices.clear()
        shouldFail = null
    }
}
