package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.FavoriteProductDao
import dev.andre.nutritionist.data.mapper.FavoriteProductEntityMapper.toDomain
import dev.andre.nutritionist.data.mapper.FavoriteProductEntityMapper.toFavoriteEntity
import dev.andre.nutritionist.data.remote.CatalogRemoteDataSource
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.repository.CardMarkKind
import dev.andre.nutritionist.domain.repository.CardMarkRepository
import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Region
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CatalogRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class CatalogRepositoryImpl(
    private val remoteDataSource: CatalogRemoteDataSource,
    private val favoriteProductDao: FavoriteProductDao,
    private val dispatchers: CoroutineDispatchers,
    /** Избранное считается отметкой «нравится» на чужой карточке. */
    private val cardMarks: CardMarkRepository? = null,
) : CatalogRepository {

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
        remoteDataSource.searchProducts(
            query = query,
            category = category,
            minCalories = minCalories,
            maxCalories = maxCalories,
            minProteins = minProteins,
            maxProteins = maxProteins,
            regionId = regionId,
            pageSize = pageSize,
            pageToken = pageToken,
            minFats = minFats,
            maxFats = maxFats,
            minCarbs = minCarbs,
            maxCarbs = maxCarbs,
            source = source,
            authorId = authorId,
            tags = tags,
        )
    }

    override suspend fun getProduct(id: ProductId, regionId: RegionId?): Result<Product> =
        withContext(dispatchers.io) {
            remoteDataSource.getProduct(id, regionId)
        }

    override suspend fun getAveragePrices(
        productIds: List<ProductId>,
        regionId: RegionId?,
    ): Result<Map<ProductId, Money>> = withContext(dispatchers.io) {
        remoteDataSource.getAveragePrices(productIds, regionId)
    }

    override suspend fun getAveragePriceItems(
        productIds: List<ProductId>,
        regionId: RegionId?,
    ): Result<Map<ProductId, Price>> = withContext(dispatchers.io) {
        remoteDataSource.getAveragePriceItems(productIds, regionId)
    }

    override suspend fun listRegions(): Result<List<Region>> = withContext(dispatchers.io) {
        remoteDataSource.listRegions()
    }

    override suspend fun createProduct(
        product: Product,
        priceRubles: Double?,
        unit: String,
        regionId: RegionId?,
    ): Result<Product> = withContext(dispatchers.io) {
        remoteDataSource.createProduct(product, priceRubles, unit, regionId)
    }

    override suspend fun updateProduct(
        product: Product,
        priceRubles: Double?,
        unit: String,
        regionId: RegionId?,
    ): Result<Product> = withContext(dispatchers.io) {
        remoteDataSource.updateProduct(product, priceRubles, unit, regionId)
            .onSuccess { updated ->
                if (favoriteProductDao.existsById(updated.id.raw)) {
                    favoriteProductDao.upsert(updated.toFavoriteEntity())
                }
            }
    }

    override suspend fun publishProduct(
        productId: ProductId,
        visibility: ContentVisibility,
    ): Result<Product> = withContext(dispatchers.io) {
        remoteDataSource.publishProduct(productId, visibility)
            .onSuccess { published ->
                if (favoriteProductDao.existsById(published.id.raw)) {
                    favoriteProductDao.upsert(published.toFavoriteEntity())
                }
            }
    }

    override suspend fun getFavoriteProductById(id: ProductId): Product? =
        withContext(dispatchers.io) {
            favoriteProductDao.getById(id.raw)?.toDomain()
        }

    override suspend fun saveFavoriteProductSnapshot(product: Product): Result<Unit> =
        withContext(dispatchers.io) {
            try {
                favoriteProductDao.upsert(product.toFavoriteEntity())
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    override suspend fun toggleFavoriteProduct(product: Product): Result<Boolean> =
        withContext(dispatchers.io) {
            try {
                val alreadyFavorite = favoriteProductDao.existsById(product.id.raw)
                if (alreadyFavorite) {
                    favoriteProductDao.deleteById(product.id.raw)
                    cardMarks?.mark(CardLink.OfProduct(product.id), CardMarkKind.LIKE, active = false)
                    Result.success(false)
                } else {
                    favoriteProductDao.upsert(product.toFavoriteEntity())
                    cardMarks?.mark(CardLink.OfProduct(product.id), CardMarkKind.LIKE, active = true)
                    Result.success(true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    override fun observeFavoriteProducts(): Flow<List<Product>> =
        favoriteProductDao.observeAll()
            .distinctUntilChanged()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(dispatchers.io)
}
