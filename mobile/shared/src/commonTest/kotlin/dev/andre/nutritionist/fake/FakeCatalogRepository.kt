package dev.andre.nutritionist.fake

import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.RegionalPrice
import dev.andre.nutritionist.domain.repository.CatalogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeCatalogRepository : CatalogRepository {

    // mutable by design: test control
    val products = mutableMapOf<ProductId, Product>()
    val averagePrices = mutableMapOf<ProductId, Money>()
    private val favoritesFlow = MutableStateFlow<List<Product>>(emptyList())
    var searchResultHandler: ((query: String, category: String, pageToken: String) -> Result<Pair<List<Product>, String>>)? = null
    var shouldThrow: Throwable? = null
    var searchCallCount: Int = 0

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
        searchCallCount++
        searchResultHandler?.let { handler ->
            return handler(query, category, pageToken)
        }
        val error = shouldThrow
        if (error != null) return Result.failure(error)

        val filtered = products.values.filter { product ->
            (query.isBlank() || product.name.contains(query, ignoreCase = true)) &&
                (category.isBlank() || product.category.equals(category, ignoreCase = true))
        }
        return Result.success(Pair(filtered, ""))
    }

    /** Молчащий сервер: карточка не приходит указанное время. */
    var getProductDelayMs = 0L

    override suspend fun getProduct(id: ProductId, regionId: RegionId?): Result<Product> {
        if (getProductDelayMs > 0) kotlinx.coroutines.delay(getProductDelayMs)
        val error = shouldThrow
        if (error != null) return Result.failure(error)

        val product = products[id] ?: return Result.failure(NoSuchElementException("Product $id not found"))
        return Result.success(product)
    }

    override suspend fun getAveragePrices(
        productIds: List<ProductId>,
        regionId: RegionId?,
    ): Result<Map<ProductId, Money>> {
        val error = shouldThrow
        if (error != null) return Result.failure(error)

        val result = productIds.mapNotNull { id ->
            val price = averagePrices[id]
            if (price != null) id to price else null
        }.toMap()

        return Result.success(result)
    }

    override suspend fun createProduct(
        product: Product,
        priceRubles: Double?,
        unit: String,
        regionId: RegionId?,
    ): Result<Product> {
        shouldThrow?.let { return Result.failure(it) }
        val newId = if (product.id.raw.isBlank()) ProductId("created-${products.size + 1}") else product.id
        val prices = priceRubles?.let {
            listOf(RegionalPrice("p-${newId.raw}", newId, regionId ?: RegionId("reg-1"), Price(Money.fromRubles(it), unit)))
        } ?: product.prices
        val created = product.copy(id = newId, prices = prices)
        products[newId] = created
        return Result.success(created)
    }

    override suspend fun updateProduct(
        product: Product,
        priceRubles: Double?,
        unit: String,
        regionId: RegionId?,
    ): Result<Product> {
        shouldThrow?.let { return Result.failure(it) }
        val prices = priceRubles?.let {
            listOf(RegionalPrice("p-${product.id.raw}", product.id, regionId ?: RegionId("reg-1"), Price(Money.fromRubles(it), unit)))
        } ?: product.prices
        val updated = product.copy(prices = prices)
        products[product.id] = updated
        if (favoritesFlow.value.any { it.id == product.id }) {
            favoritesFlow.value = favoritesFlow.value.map { if (it.id == product.id) updated else it }
        }
        return Result.success(updated)
    }

    override suspend fun publishProduct(
        productId: ProductId,
        visibility: ContentVisibility,
    ): Result<Product> {
        shouldThrow?.let { return Result.failure(it) }
        val existing = products[productId] ?: return Result.failure(NoSuchElementException("Product $productId not found"))
        val published = existing.copy(visibility = visibility)
        products[productId] = published
        if (favoritesFlow.value.any { it.id == productId }) {
            favoritesFlow.value = favoritesFlow.value.map { if (it.id == productId) published else it }
        }
        return Result.success(published)
    }

    override suspend fun getFavoriteProductById(id: ProductId): Product? =
        favoritesFlow.value.firstOrNull { it.id == id }

    override suspend fun saveFavoriteProductSnapshot(product: Product): Result<Unit> {
        shouldThrow?.let { return Result.failure(it) }
        favoritesFlow.value = listOf(product) + favoritesFlow.value.filterNot { it.id == product.id }
        return Result.success(Unit)
    }

    override suspend fun toggleFavoriteProduct(product: Product): Result<Boolean> {
        val error = shouldThrow
        if (error != null) return Result.failure(error)

        val current = favoritesFlow.value
        val exists = current.any { it.id == product.id }
        return if (exists) {
            favoritesFlow.value = current.filterNot { it.id == product.id }
            Result.success(false)
        } else {
            favoritesFlow.value = listOf(product) + current
            Result.success(true)
        }
    }

    override fun observeFavoriteProducts(): Flow<List<Product>> = favoritesFlow.asStateFlow()

    fun setFavorites(items: List<Product>) {
        favoritesFlow.value = items
    }

    fun reset() {
        products.clear()
        averagePrices.clear()
        favoritesFlow.value = emptyList()
        searchResultHandler = null
        shouldThrow = null
        searchCallCount = 0
    }
}
