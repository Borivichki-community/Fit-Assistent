package dev.andre.nutritionist.catalog.service

import dev.andre.nutritionist.catalog.persistence.entity.ProductEntity
import dev.andre.nutritionist.catalog.persistence.entity.ProductImageEntity
import dev.andre.nutritionist.catalog.persistence.entity.RegionEntity
import dev.andre.nutritionist.catalog.persistence.entity.RegionalPriceEntity
import dev.andre.nutritionist.catalog.persistence.repository.KeysetSearchResult
import dev.andre.nutritionist.catalog.persistence.repository.ProductImageJpaRepository
import dev.andre.nutritionist.catalog.persistence.repository.ProductJpaRepository
import dev.andre.nutritionist.catalog.persistence.repository.ProductSearchCriteria
import dev.andre.nutritionist.catalog.persistence.repository.RegionJpaRepository
import dev.andre.nutritionist.catalog.persistence.repository.RegionalPriceJpaRepository
import org.hibernate.Hibernate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

data class AveragePriceResult(
    val productId: UUID,
    val averagePrice: BigDecimal,
    val currency: String,
    val regionCount: Int,
    val unit: String = "KG",
)

private const val PUBLIC = "PUBLIC"
private const val PRIVATE = "PRIVATE"
private const val NUTRITION_SCALE = 2

@Service
class CatalogService(
    private val productRepository: ProductJpaRepository,
    private val regionRepository: RegionJpaRepository,
    private val regionalPriceRepository: RegionalPriceJpaRepository,
    private val productImageRepository: ProductImageJpaRepository,
) {
    @Transactional(readOnly = true)
    fun searchProducts(criteria: ProductSearchCriteria): KeysetSearchResult<ProductEntity> {
        val searchResult = productRepository.searchProducts(criteria)
        if (searchResult.items.isEmpty()) return searchResult

        val productIds = searchResult.items.map { it.id }
        val productsWithPrices = productRepository.findWithPricesAndRegionsByIdIn(productIds).associateBy { it.id }
        val hydratedItems = searchResult.items.map { productsWithPrices[it.id] ?: it }
        // Отметки читаются внутри транзакции пакетными запросами (@BatchSize).
        hydratedItems.forEach { Hibernate.initialize(it.tags) }
        return searchResult.copy(items = hydratedItems)
    }

    @Transactional(readOnly = true)
    fun findProductsByNutrition(
        minCalories: BigDecimal,
        maxCalories: BigDecimal,
        minProteins: BigDecimal,
    ): List<ProductEntity> =
        productRepository.findByCaloriesPer100gBetweenAndProteinsPer100gGreaterThanEqual(
            minCalories = minCalories,
            maxCalories = maxCalories,
            minProteins = minProteins,
        )

    @Transactional(readOnly = true)
    fun findProductsByCategory(category: String): List<ProductEntity> = productRepository.findByCategoryIgnoreCase(category)

    @Transactional(readOnly = true)
    fun getProductWithPrices(productId: UUID): ProductEntity {
        val product =
            productRepository.findWithPricesAndRegionsById(productId)
                ?: throw NoSuchElementException("Product with id $productId not found")
        Hibernate.initialize(product.tags)
        return product
    }

    @Transactional(readOnly = true)
    fun getActiveRegions(): List<RegionEntity> = regionRepository.findByIsActiveTrue()

    @Transactional(readOnly = true)
    fun getRegionById(regionId: UUID): RegionEntity =
        regionRepository.findById(regionId).orElseThrow {
            NoSuchElementException("Region with id $regionId not found")
        }

    @Transactional
    fun createOrUpdateProduct(product: ProductEntity): ProductEntity = productRepository.save(product)

    @Transactional
    fun createUserProduct(
        authorId: String,
        name: String,
        barcode: String?,
        category: String,
        caloriesPer100g: BigDecimal,
        proteinsPer100g: BigDecimal,
        fatsPer100g: BigDecimal,
        carbsPer100g: BigDecimal,
        visibility: String,
        description: String?,
        manufacturer: String?,
        country: String?,
        shelfLife: String?,
        storageConditions: String?,
        price: BigDecimal?,
        currency: String,
        unit: String,
        regionId: UUID?,
        tags: Set<String> = emptySet(),
        isTrusted: Boolean = false,
        productId: UUID? = null,
        originId: UUID? = null,
        pieceWeightGrams: BigDecimal? = null,
    ): ProductEntity {
        // Повтор запроса с тем же идентификатором не создаёт вторую карточку, а доводит первую до присланной.
        val existing = productId?.let { productRepository.findById(it).orElse(null) }
        if (existing != null) {
            if (existing.authorId != authorId) throw SecurityException("Product id ${existing.id} is already taken")
            return updateUserProduct(
                productId = existing.id,
                callerUserId = authorId,
                isAdmin = false,
                name = name,
                barcode = barcode,
                category = category,
                caloriesPer100g = caloriesPer100g,
                proteinsPer100g = proteinsPer100g,
                fatsPer100g = fatsPer100g,
                carbsPer100g = carbsPer100g,
                visibility = visibility.takeIf { it == PUBLIC },
                description = description,
                manufacturer = manufacturer,
                country = country,
                shelfLife = shelfLife,
                storageConditions = storageConditions,
                price = price,
                currency = currency,
                unit = unit,
                regionId = regionId,
                tags = tags,
                isTrusted = isTrusted,
                pieceWeightGrams = pieceWeightGrams,
            )
        }
        // Недоступный или удалённый оригинал не мешает сохранить копию, просто без ссылки.
        val origin =
            originId
                ?.let { productRepository.findById(it).orElse(null) }
                ?.takeIf { it.visibility != PRIVATE || it.authorId == authorId }
        val normalizedBarcode = barcode?.trim()?.takeIf { it.isNotEmpty() }
        val product =
            ProductEntity(
                id = productId ?: UUID.randomUUID(),
                originProductId = origin?.id,
                name = PublicationRules.cleanName(name),
                barcode = normalizedBarcode,
                category = category.trim().ifEmpty { "OTHER" },
                caloriesPer100g = caloriesPer100g,
                proteinsPer100g = proteinsPer100g,
                fatsPer100g = fatsPer100g,
                carbsPer100g = carbsPer100g,
                authorId = authorId,
                visibility = visibility,
                description = description?.trim()?.takeIf { it.isNotEmpty() },
                manufacturer = manufacturer?.trim()?.takeIf { it.isNotEmpty() },
                country = country?.trim()?.takeIf { it.isNotEmpty() },
                shelfLife = shelfLife?.trim()?.takeIf { it.isNotEmpty() },
                storageConditions = storageConditions?.trim()?.takeIf { it.isNotEmpty() },
                isVerified = false,
                createdAt = Instant.now(),
                tags = tags.toMutableSet(),
                pieceWeightGrams = pieceWeightGrams?.takeIf { it.signum() > 0 },
            )
        applyPublicationRules(product, wasPublic = false, isAdmin = false, isTrusted = isTrusted)
        val saved = productRepository.saveAndFlush(product)
        if (origin != null) copyPhoto(from = origin, to = saved)
        upsertOptionalPrice(
            product = saved,
            price = price,
            currency = currency,
            unit = unit,
            regionId = regionId,
        )
        return getProductWithPrices(saved.id)
    }

    @Transactional
    fun updateUserProduct(
        productId: UUID,
        callerUserId: String,
        isAdmin: Boolean,
        name: String,
        barcode: String?,
        category: String,
        caloriesPer100g: BigDecimal,
        proteinsPer100g: BigDecimal,
        fatsPer100g: BigDecimal,
        carbsPer100g: BigDecimal,
        visibility: String?,
        description: String?,
        manufacturer: String?,
        country: String?,
        shelfLife: String?,
        storageConditions: String?,
        price: BigDecimal?,
        currency: String,
        unit: String,
        regionId: UUID?,
        tags: Set<String>? = null,
        isTrusted: Boolean = false,
        pieceWeightGrams: BigDecimal? = null,
    ): ProductEntity {
        val product = getProductWithPrices(productId)
        if (!isAdmin && product.authorId != callerUserId) {
            throw SecurityException("Only the product author or admin can update product $productId")
        }
        val wasPublic = product.visibility == PUBLIC
        val before = contentOf(product)
        product.name = PublicationRules.cleanName(name)
        product.barcode = barcode?.trim()?.takeIf { it.isNotEmpty() }
        product.category = category.trim().ifEmpty { "OTHER" }
        product.caloriesPer100g = caloriesPer100g
        product.proteinsPer100g = proteinsPer100g
        product.fatsPer100g = fatsPer100g
        product.carbsPer100g = carbsPer100g
        if (!visibility.isNullOrBlank()) {
            product.visibility = visibility
        }
        product.description = description?.trim()?.takeIf { it.isNotEmpty() }
        product.manufacturer = manufacturer?.trim()?.takeIf { it.isNotEmpty() }
        product.country = country?.trim()?.takeIf { it.isNotEmpty() }
        product.shelfLife = shelfLife?.trim()?.takeIf { it.isNotEmpty() }
        product.storageConditions = storageConditions?.trim()?.takeIf { it.isNotEmpty() }
        if (pieceWeightGrams != null) {
            product.pieceWeightGrams = pieceWeightGrams.takeIf { it.signum() > 0 }
        }
        if (tags != null) {
            product.tags.retainAll(tags)
            product.tags.addAll(tags)
        }

        // Изменённая автором карточка снимается с публикации: другие видят только то, что он опубликовал.
        if (wasPublic && !isAdmin && (contentOf(product) != before || isNewPrice(product, price, unit, regionId))) {
            product.visibility = PRIVATE
        }
        applyPublicationRules(product, wasPublic, isAdmin, isTrusted)
        productRepository.saveAndFlush(product)
        upsertOptionalPrice(
            product = product,
            price = price,
            currency = currency,
            unit = unit,
            regionId = regionId,
        )
        return getProductWithPrices(productId)
    }

    @Transactional
    fun publishUserProduct(
        productId: UUID,
        callerUserId: String,
        isAdmin: Boolean,
        visibility: String,
        isTrusted: Boolean = false,
    ): ProductEntity {
        val product = getProductWithPrices(productId)
        if (!isAdmin && product.authorId != callerUserId) {
            throw SecurityException("Only the product author or admin can publish product $productId")
        }
        val wasPublic = product.visibility == PUBLIC
        product.visibility = visibility
        applyPublicationRules(product, wasPublic, isAdmin, isTrusted)
        productRepository.saveAndFlush(product)
        return getProductWithPrices(productId)
    }

    /** Всё, что заполняет автор, кроме цены, фото и статуса. */
    private fun contentOf(product: ProductEntity): List<Any?> =
        listOf(
            product.name,
            product.barcode,
            product.category,
            product.caloriesPer100g.rounded(),
            product.proteinsPer100g.rounded(),
            product.fatsPer100g.rounded(),
            product.carbsPer100g.rounded(),
            product.description,
            product.manufacturer,
            product.country,
            product.shelfLife,
            product.storageConditions,
            product.pieceWeightGrams?.rounded(),
            product.tags.toSortedSet().toList(),
        )

    private fun BigDecimal.rounded(): BigDecimal = setScale(NUTRITION_SCALE, RoundingMode.HALF_UP)

    private fun isNewPrice(
        product: ProductEntity,
        price: BigDecimal?,
        unit: String,
        regionId: UUID?,
    ): Boolean {
        if (price == null || price <= BigDecimal.ZERO) return false
        val region = priceRegion(regionId)?.id ?: return false
        val current = regionalPriceRepository.findByProductIdAndRegionId(product.id, region) ?: return true
        return current.price.compareTo(price.rounded()) != 0 || current.unit != unit.ifBlank { "100G" }
    }

    private fun copyPhoto(
        from: ProductEntity,
        to: ProductEntity,
    ) {
        val imageId = from.imageId ?: return
        val photo = productImageRepository.findById(from.id).orElse(null) ?: return
        productImageRepository.save(ProductImageEntity(productId = to.id, content = photo.content))
        to.imageId = imageId
        productRepository.saveAndFlush(to)
    }

    /** Curators are trusted; private cards are the author's own business. */
    private fun applyPublicationRules(
        product: ProductEntity,
        wasPublic: Boolean,
        isAdmin: Boolean,
        isTrusted: Boolean,
    ) {
        if (isAdmin || product.visibility != PUBLIC) return
        PublicationRules.requirePublishable(
            name = product.name,
            calories = product.caloriesPer100g,
            proteins = product.proteinsPer100g,
            fats = product.fatsPer100g,
            carbs = product.carbsPer100g,
        )
        if (wasPublic) return
        val author = product.authorId ?: return
        if (!isTrusted &&
            productRepository.countByAuthorIdAndVisibilityAndIdNot(author, PUBLIC, product.id) >=
            PublicationRules.UNTRUSTED_LIMIT
        ) {
            throw PublicationLimitException(
                "Опубликовано ${PublicationRules.UNTRUSTED_LIMIT} продуктов — это предел обычного профиля. " +
                    "Отправьте заявку на доверенный профиль в разделе «Мои публикации»",
            )
        }
        val now = Instant.now()
        val recent = productRepository.countByAuthorIdAndPublishedAtAfter(author, now.minus(1, ChronoUnit.DAYS))
        if (recent >= PublicationRules.DAILY_LIMIT) {
            throw PublicationLimitException(
                "За сутки можно опубликовать не больше ${PublicationRules.DAILY_LIMIT} продуктов. Попробуйте позже",
            )
        }
        product.publishedAt = now
    }

    private fun upsertOptionalPrice(
        product: ProductEntity,
        price: BigDecimal?,
        currency: String,
        unit: String,
        regionId: UUID?,
    ) {
        if (price == null || price <= BigDecimal.ZERO) return
        val region = priceRegion(regionId) ?: return
        upsertRegionalPrice(
            productId = product.id,
            regionId = region.id,
            price = price,
            currency = currency.ifBlank { "RUB" },
            unit = unit.ifBlank { "100G" },
        )
    }

    /** Регион, под которым сохраняется цена из карточки. Вместо выключенного берётся один из включённых. */
    private fun priceRegion(regionId: UUID?): RegionEntity? {
        if (regionId == null) return regionRepository.findByIsActiveTrue().firstOrNull()
        val chosen = regionRepository.findById(regionId).orElse(null) ?: return null
        return if (chosen.isActive) chosen else regionRepository.findByIsActiveTrue().firstOrNull()
    }

    @Transactional
    fun createOrUpdateRegion(region: RegionEntity): RegionEntity = regionRepository.save(region)

    @Transactional(readOnly = true)
    fun getAveragePrices(
        productIds: List<UUID>,
        regionId: UUID? = null,
    ): List<AveragePriceResult> {
        if (productIds.isEmpty()) return emptyList()

        val offered = regionRepository.findByIsActiveTrue().map { it.id }.toSet()
        // Выключенный регион равносилен «все регионы»: он мог остаться в профиле с прошлых версий.
        val chosen = regionId?.takeIf { it in offered }

        return productIds.mapNotNull { productId ->
            val prices =
                if (chosen != null) {
                    listOfNotNull(regionalPriceRepository.findByProductIdAndRegionId(productId, chosen))
                } else {
                    regionalPriceRepository.findByProductId(productId).filter { it.region.id in offered }
                }

            if (prices.isEmpty()) {
                null
            } else {
                val sum = prices.map { it.price }.reduce { acc, p -> acc + p }
                val avg = sum.divide(BigDecimal(prices.size), 2, RoundingMode.HALF_UP)
                AveragePriceResult(
                    productId = productId,
                    averagePrice = avg,
                    currency = prices.first().currency,
                    regionCount = prices.size,
                    unit = prices.first().unit.ifBlank { "KG" },
                )
            }
        }
    }

    @Transactional
    fun upsertRegionalPrice(
        productId: UUID,
        regionId: UUID,
        price: BigDecimal,
        currency: String = "RUB",
        unit: String = "PIECE",
    ): RegionalPriceEntity {
        val product =
            productRepository.findById(productId).orElseThrow {
                NoSuchElementException("Product with id $productId not found")
            }
        val region =
            regionRepository.findById(regionId).orElseThrow {
                NoSuchElementException("Region with id $regionId not found")
            }

        val existingPrice = regionalPriceRepository.findByProductIdAndRegionId(productId, regionId)
        val priceEntity =
            if (existingPrice != null) {
                existingPrice.price = price
                existingPrice.currency = currency
                existingPrice.unit = unit
                existingPrice.updatedAt = Instant.now()
                existingPrice
            } else {
                RegionalPriceEntity(
                    id = UUID.randomUUID(),
                    product = product,
                    region = region,
                    price = price,
                    currency = currency,
                    unit = unit,
                    updatedAt = Instant.now(),
                )
            }
        val savedPrice = regionalPriceRepository.save(priceEntity)
        if (existingPrice == null && product.prices.none { it.id == savedPrice.id }) {
            product.prices.add(savedPrice)
        }
        return savedPrice
    }
}
