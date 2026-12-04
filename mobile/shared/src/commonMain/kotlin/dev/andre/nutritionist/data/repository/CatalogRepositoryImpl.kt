package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.DeviceProductDao
import dev.andre.nutritionist.data.local.dao.FavoriteProductDao
import dev.andre.nutritionist.data.local.entity.DeviceProductEntity
import dev.andre.nutritionist.data.mapper.FavoriteProductEntityMapper.toDomain
import dev.andre.nutritionist.data.mapper.FavoriteProductEntityMapper.toFavoriteEntity
import dev.andre.nutritionist.data.remote.CatalogRemoteDataSource
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Region
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.RegionalPrice
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.hasSameContentAs
import dev.andre.nutritionist.domain.repository.CardMarkKind
import dev.andre.nutritionist.domain.repository.CardMarkRepository
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.sync.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class CatalogRepositoryImpl(
    private val remoteDataSource: CatalogRemoteDataSource,
    private val favoriteProductDao: FavoriteProductDao,
    private val dispatchers: CoroutineDispatchers,
    /** Избранное считается отметкой «нравится» на чужой карточке. */
    private val cardMarks: CardMarkRepository? = null,
    private val deviceProductDao: DeviceProductDao,
    private val userIdProvider: UserIdProvider? = null,
    private val syncScheduler: SyncScheduler? = null,
    /** Карточки этих авторов в поиске не показываются. */
    private val hiddenAuthors: () -> Set<UserId> = { emptySet() },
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
        ).map { (products, nextPageToken) ->
            val hidden = hiddenAuthors()
            products.filterNot { product -> hidden.any { it == product.authorId } } to nextPageToken
        }
    }

    /** Неотправленная карточка новее серверной; без связи показывается сохранённая на устройстве. */
    override suspend fun getProduct(id: ProductId, regionId: RegionId?): Result<Product> =
        withContext(dispatchers.io) {
            val saved = deviceProductDao.getById(id.raw)
            if (saved != null && saved.syncStatus == SyncStatus.PENDING.name) {
                return@withContext Result.success(saved.card.toDomain())
            }
            val fallback = saved?.card?.toDomain() ?: favoriteProductDao.getById(id.raw)?.toDomain()
            // Карточка, уже лежащая на устройстве, не ждёт молчащий сервер дольше пары секунд.
            val remoteCard = if (fallback != null) {
                sendWithoutWaiting { remoteDataSource.getProduct(id, regionId) }
            } else {
                remoteDataSource.getProduct(id, regionId)
            }
            remoteCard
                .onSuccess { remote ->
                    if (saved != null) deviceProductDao.upsert(remote.onDevice(saved.regionId, SyncStatus.SYNCED, true))
                }
                .recoverCatching { error ->
                    if (error is CancellationException) throw error
                    fallback ?: throw error
                }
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
        val id = product.id.takeIf { it.raw.isNotBlank() } ?: ProductId.generate()
        val owner = userIdProvider?.getUserId() ?: product.authorId
        save(product.copy(id = id, authorId = owner), priceRubles, unit, regionId, isNew = true)
    }

    override suspend fun updateProduct(
        product: Product,
        priceRubles: Double?,
        unit: String,
        regionId: RegionId?,
    ): Result<Product> = withContext(dispatchers.io) {
        save(product, priceRubles, unit, regionId, isNew = false)
    }

    /** Сначала запись на устройстве, потом сервер: без связи изменение уйдёт фоновой синхронизацией. */
    private suspend fun save(
        product: Product,
        priceRubles: Double?,
        unit: String,
        regionId: RegionId?,
        isNew: Boolean,
    ): Result<Product> {
        val previous = deviceProductDao.getById(product.id.raw)
        val favorite = favoriteProductDao.getById(product.id.raw)
        val isOnServer = previous?.isOnServer ?: !isNew
        val priced = product.withPrice(priceRubles, unit, regionId)
        val before = previous?.card?.toDomain() ?: favorite?.toDomain()
        // Изменённая карточка снимается с публикации; на сервере действует то же правило.
        val isChangedPublication = isOnServer && before?.visibility == ContentVisibility.PUBLIC &&
            !before.hasSameContentAs(priced)
        val local = if (isChangedPublication) priced.copy(visibility = ContentVisibility.PRIVATE) else priced

        deviceProductDao.upsert(local.onDevice(regionId?.raw, SyncStatus.PENDING, isOnServer))
        if (favorite != null) favoriteProductDao.upsert(local.toFavoriteEntity())

        val sent = sendWithoutWaiting { send(local, priceRubles, unit, regionId, isOnServer) }
        val error = sent.exceptionOrNull() ?: return sent.onSuccess { remember(it, regionId?.raw) }
        if (error is CancellationException) throw error
        if (error is DomainError.NetworkUnavailable) {
            syncScheduler?.scheduleDiarySync()
            return Result.success(local)
        }
        // Отвергнутое сервером изменение не остаётся на устройстве.
        if (previous != null) deviceProductDao.upsert(previous) else deviceProductDao.deleteById(local.id.raw)
        if (favorite != null) favoriteProductDao.upsert(favorite)
        return Result.failure(error)
    }

    private suspend fun send(
        product: Product,
        priceRubles: Double?,
        unit: String,
        regionId: RegionId?,
        isOnServer: Boolean,
    ): Result<Product> {
        if (!isOnServer) return remoteDataSource.createProduct(product, priceRubles, unit, regionId)
        val updated = remoteDataSource.updateProduct(product, priceRubles, unit, regionId)
        return if (updated.exceptionOrNull() is DomainError.NotFound) {
            remoteDataSource.createProduct(product, priceRubles, unit, regionId)
        } else {
            updated
        }
    }

    private suspend fun remember(product: Product, regionId: String?) {
        deviceProductDao.upsert(product.onDevice(regionId, SyncStatus.SYNCED, isOnServer = true))
        if (favoriteProductDao.existsById(product.id.raw)) {
            favoriteProductDao.upsert(product.toFavoriteEntity())
        }
    }

    override suspend fun publishProduct(
        productId: ProductId,
        visibility: ContentVisibility,
    ): Result<Product> = withContext(dispatchers.io) {
        // Неотправленные изменения должны оказаться на сервере раньше публикации.
        val pending = deviceProductDao.getById(productId.raw)?.takeIf { it.syncStatus == SyncStatus.PENDING.name }
        if (pending != null) {
            val failure = push(pending).exceptionOrNull()
            if (failure != null) return@withContext Result.failure(failure)
        }
        remoteDataSource.publishProduct(productId, visibility)
            .onSuccess { published -> remember(published, pending?.regionId) }
    }

    override suspend fun syncPendingProducts(userId: UserId): Result<Unit> = withContext(dispatchers.io) {
        for (row in deviceProductDao.getPending(userId.raw)) {
            val error = push(row).exceptionOrNull() ?: continue
            if (error is DomainError.NetworkUnavailable) return@withContext Result.failure(error)
            // Отвергнутую карточку повторять бессмысленно: она остаётся только на устройстве.
            deviceProductDao.upsert(row.copy(syncStatus = SyncStatus.FAILED.name))
        }
        Result.success(Unit)
    }

    private suspend fun push(row: DeviceProductEntity): Result<Product> {
        val product = row.card.toDomain()
        val price = product.prices.firstOrNull()?.price
        val sent = send(
            product = product,
            priceRubles = price?.let { it.amount.amountMinor / 100.0 },
            unit = price?.unit ?: "100G",
            regionId = row.regionId?.let(::RegionId),
            isOnServer = row.isOnServer,
        )
        val error = sent.exceptionOrNull()
        if (error is CancellationException) throw error
        sent.onSuccess { remote ->
            // Пока шла отправка, карточку могли изменить ещё раз: новая правка остаётся в очереди.
            val current = deviceProductDao.getById(row.card.id)
            if (current == null || current.card == row.card) {
                remember(remote, row.regionId)
            } else {
                deviceProductDao.upsert(current.copy(isOnServer = true))
            }
        }
        return sent
    }

    override suspend fun keepProductOnDevice(product: Product) {
        withContext(dispatchers.io) {
            if (product.id.raw.isBlank()) return@withContext
            val saved = deviceProductDao.getById(product.id.raw)
            if (saved == null || saved.syncStatus == SyncStatus.SYNCED.name) {
                deviceProductDao.upsert(product.onDevice(saved?.regionId, SyncStatus.SYNCED, isOnServer = true))
            }
        }
    }

    override fun observeDeviceProducts(): Flow<List<Product>> =
        deviceProductDao.observeAll()
            .distinctUntilChanged()
            .map { rows -> rows.map { it.card.toDomain() }.filter { it.isVisibleToSession() } }
            .flowOn(dispatchers.io)

    private fun Product.isVisibleToSession(): Boolean {
        val users = userIdProvider ?: return true
        return visibility == ContentVisibility.PUBLIC || authorId == null || authorId == users.getUserId()
    }

    override suspend fun findOwnCopy(originId: ProductId): Product? = withContext(dispatchers.io) {
        val owner = userIdProvider?.getUserId() ?: return@withContext null
        deviceProductDao.findCopy(originId.raw, owner.raw)?.card?.toDomain()
    }

    override fun observeCopiedProductIds(): Flow<Set<ProductId>> {
        val owner = userIdProvider?.getUserId() ?: return flowOf(emptySet())
        return deviceProductDao.observeCopiedOrigins(owner.raw)
            .distinctUntilChanged()
            .map { origins -> origins.mapTo(mutableSetOf()) { ProductId(it) } as Set<ProductId> }
            .flowOn(dispatchers.io)
    }

    override suspend fun replaceFavoriteWithCopy(originId: ProductId, copy: Product) {
        withContext(dispatchers.io) {
            val origin = favoriteProductDao.getById(originId.raw) ?: return@withContext
            // Копия занимает место оригинала в списке.
            favoriteProductDao.upsert(copy.toFavoriteEntity().copy(savedAt = origin.savedAt))
            favoriteProductDao.deleteById(originId.raw)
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

    private fun Product.onDevice(regionId: String?, status: SyncStatus, isOnServer: Boolean) = DeviceProductEntity(
        card = toFavoriteEntity(),
        regionId = regionId,
        syncStatus = status.name,
        isOnServer = isOnServer,
    )

    private fun Product.withPrice(priceRubles: Double?, unit: String, regionId: RegionId?): Product {
        if (priceRubles == null || priceRubles <= 0.0) return this
        val region = regionId ?: prices.firstOrNull()?.regionId ?: RegionId("")
        val price = RegionalPrice(
            id = prices.firstOrNull()?.id.orEmpty(),
            productId = id,
            regionId = region,
            price = Price(amount = Money.fromRubles(priceRubles), unit = unit),
        )
        return copy(prices = listOf(price))
    }
}
