package dev.andre.nutritionist.data.mapper

import dev.andre.nutritionist.data.local.entity.FavoriteProductEntity
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.ExtraTags
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.RegionalPrice
import dev.andre.nutritionist.domain.model.UserId
import kotlin.time.Clock
import kotlin.time.Instant

object FavoriteProductEntityMapper {

    fun FavoriteProductEntity.toDomain(): Product {
        val productIdValue = ProductId(productId)
        val regionalPrices = priceAmountMinor?.let { minor ->
            listOf(
                RegionalPrice(
                    id = "fav-price-${productId}",
                    productId = productIdValue,
                    regionId = RegionId(""),
                    price = Price(
                        amount = Money.fromMinor(minor),
                        unit = priceUnit.ifBlank { "100G" },
                    ),
                ),
            )
        } ?: emptyList()

        return Product(
            id = productIdValue,
            name = name,
            barcode = barcode,
            category = category,
            nutritionPer100g = NutritionFacts(
                calories = calories,
                proteins = proteins,
                fats = fats,
                carbs = carbs,
            ),
            prices = regionalPrices,
            authorId = authorId?.takeIf { it.isNotBlank() }?.let(::UserId),
            visibility = when (visibility.uppercase()) {
                "PRIVATE" -> ContentVisibility.PRIVATE
                "LINK_ONLY" -> ContentVisibility.LINK_ONLY
                else -> ContentVisibility.PUBLIC
            },
            description = description,
            manufacturer = manufacturer,
            country = country,
            shelfLife = shelfLife,
            storageConditions = storageConditions,
            isVerified = isVerified,
            tags = DietTag.decode(tags),
            extraTags = ExtraTags.decode(tags),
            imageId = imageId?.let(::ImageId),
            originId = originId?.let(::ProductId),
            pieceWeightGrams = pieceWeightGrams,
        )
    }

    fun Product.toFavoriteEntity(
        savedAt: Instant = Clock.System.now(),
    ): FavoriteProductEntity {
        val primaryPrice = prices.firstOrNull()?.price
        return FavoriteProductEntity(
            id = id.raw,
            productId = id.raw,
            name = name,
            category = category,
            calories = nutritionPer100g.calories,
            proteins = nutritionPer100g.proteins,
            fats = nutritionPer100g.fats,
            carbs = nutritionPer100g.carbs,
            priceAmountMinor = primaryPrice?.amount?.amountMinor,
            savedAt = savedAt.toEpochMilliseconds(),
            barcode = barcode,
            description = description,
            manufacturer = manufacturer,
            country = country,
            shelfLife = shelfLife,
            storageConditions = storageConditions,
            authorId = authorId?.raw,
            visibility = when (visibility) {
                ContentVisibility.PRIVATE -> "PRIVATE"
                ContentVisibility.LINK_ONLY -> "LINK_ONLY"
                ContentVisibility.PUBLIC,
                ContentVisibility.UNSPECIFIED,
                -> "PUBLIC"
            },
            isVerified = isVerified,
            priceUnit = primaryPrice?.unit ?: "100G",
            currency = Money.CURRENCY_RUB,
            tags = DietTag.encode(tags, extraTags),
            imageId = imageId?.raw,
            originId = originId?.raw,
            pieceWeightGrams = pieceWeightGrams,
        )
    }
}
