package dev.andre.nutritionist.domain.repository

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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface CatalogRepository {
    suspend fun searchProducts(
        query: String = "",
        category: String = "",
        minCalories: Double? = null,
        maxCalories: Double? = null,
        minProteins: Double? = null,
        maxProteins: Double? = null,
        regionId: RegionId? = null,
        pageSize: Int = 20,
        pageToken: String = "",
        minFats: Double? = null,
        maxFats: Double? = null,
        minCarbs: Double? = null,
        maxCarbs: Double? = null,
        source: CatalogSearchSource = CatalogSearchSource.ALL,
        authorId: UserId? = null,
        tags: Set<DietTag> = emptySet(),
    ): Result<Pair<List<Product>, String>>

    suspend fun getProduct(id: ProductId, regionId: RegionId? = null): Result<Product>

    suspend fun getAveragePrices(productIds: List<ProductId>, regionId: RegionId? = null): Result<Map<ProductId, Money>>

    suspend fun getAveragePriceItems(
        productIds: List<ProductId>,
        regionId: RegionId? = null,
    ): Result<Map<ProductId, Price>> = getAveragePrices(productIds, regionId).map { map ->
        map.mapValues { (_, money) -> Price(amount = money, unit = "KG") }
    }

    suspend fun listRegions(): Result<List<Region>> = Result.success(DefaultRegions.ALL)

    /**
     * Карточка сначала сохраняется на устройстве и без связи уходит на сервер позже.
     * Непустой идентификатор сохраняется, пустой выбирается устройством.
     */
    suspend fun createProduct(
        product: Product,
        priceRubles: Double? = null,
        unit: String = "100G",
        regionId: RegionId? = null,
    ): Result<Product>

    suspend fun updateProduct(
        product: Product,
        priceRubles: Double? = null,
        unit: String = "100G",
        regionId: RegionId? = null,
    ): Result<Product>

    suspend fun publishProduct(
        productId: ProductId,
        visibility: ContentVisibility = ContentVisibility.PUBLIC,
    ): Result<Product>

    suspend fun getFavoriteProductById(id: ProductId): Product?

    suspend fun toggleFavoriteProduct(product: Product): Result<Boolean>

    suspend fun saveFavoriteProductSnapshot(product: Product): Result<Unit>

    fun observeFavoriteProducts(): Flow<List<Product>>

    /** Сохраняет снимок карточки, чтобы дневник и планы открывали её без связи. */
    suspend fun keepProductOnDevice(product: Product) = Unit

    /** Продукты на устройстве: свои и снимки тех, что лежат в дневнике и планах. */
    fun observeDeviceProducts(): Flow<List<Product>> = flowOf(emptyList())

    /** Копия этой карточки, сделанная пользователем. */
    suspend fun findOwnCopy(originId: ProductId): Product? = null

    /** Карточки, у которых есть копия пользователя: для пометки в поиске. */
    fun observeCopiedProductIds(): Flow<Set<ProductId>> = flowOf(emptySet())

    /** Копия занимает место оригинала в избранном; отметка «нравится» остаётся у оригинала. */
    suspend fun replaceFavoriteWithCopy(originId: ProductId, copy: Product) = Unit

    /** Отправляет карточки, сохранённые без связи. Ошибка означает «повторить позже». */
    suspend fun syncPendingProducts(userId: UserId): Result<Unit> = Result.success(Unit)
}
