package dev.andre.nutritionist.data.mapper

import com.budgetntr.proto.catalog.v1.CatalogNutritionFactsProto
import com.budgetntr.proto.catalog.v1.CreateProductRequest
import com.budgetntr.proto.catalog.v1.ProductItemProto
import com.budgetntr.proto.catalog.v1.RegionalPriceItemProto
import com.budgetntr.proto.catalog.v1.UpdateProductRequest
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

object CatalogDtoMapper {

    fun ProductItemProto.toDomain(): Product = Product(
        id = ProductId(id),
        name = name,
        barcode = barcode.ifEmpty { null },
        category = category,
        nutritionPer100g = nutrition.toDomain(),
        prices = prices.map { it.toDomain() },
        authorId = authorId.takeIf { it.isNotBlank() }?.let(::UserId),
        visibility = when (visibility.uppercase()) {
            "PRIVATE" -> ContentVisibility.PRIVATE
            "LINK_ONLY" -> ContentVisibility.LINK_ONLY
            "PUBLIC" -> ContentVisibility.PUBLIC
            else -> ContentVisibility.PUBLIC
        },
        description = description.ifEmpty { null },
        manufacturer = manufacturer.ifEmpty { null },
        country = country.ifEmpty { null },
        shelfLife = shelfLife.ifEmpty { null },
        storageConditions = storageConditions.ifEmpty { null },
        tags = DietTag.fromCodes(tags),
        extraTags = ExtraTags.fromCodes(tags),
        likesCount = likesCount,
        copiesCount = copiesCount,
        imageId = imageId.takeIf { it.isNotBlank() }?.let(::ImageId),
        isVerified = isVerified,
        originId = originProductId.takeIf { it.isNotBlank() }?.let(::ProductId),
        pieceWeightGrams = pieceWeightGrams?.takeIf { it > 0.0 },
    )

    fun Product.toCreateProductRequest(
        priceRubles: Double? = null,
        unit: String = "100G",
        regionId: RegionId? = null,
    ): CreateProductRequest = CreateProductRequest(
        name = name,
        barcode = barcode.orEmpty(),
        category = category,
        nutrition = CatalogNutritionFactsProto(
            caloriesPer100g = nutritionPer100g.calories,
            proteinsPer100g = nutritionPer100g.proteins,
            fatsPer100g = nutritionPer100g.fats,
            carbsPer100g = nutritionPer100g.carbs,
        ),
        visibility = when (visibility) {
            ContentVisibility.PUBLIC -> "PUBLIC"
            ContentVisibility.LINK_ONLY -> "LINK_ONLY"
            ContentVisibility.PRIVATE,
            ContentVisibility.UNSPECIFIED,
            -> "PRIVATE"
        },
        description = description.orEmpty(),
        manufacturer = manufacturer.orEmpty(),
        country = country.orEmpty(),
        shelfLife = shelfLife.orEmpty(),
        storageConditions = storageConditions.orEmpty(),
        price = priceRubles,
        currency = Money.CURRENCY_RUB,
        unit = unit,
        regionId = regionId?.raw.orEmpty(),
        tags = DietTag.codes(tags, extraTags),
        productId = id.raw,
        originProductId = originId?.raw.orEmpty(),
        pieceWeightGrams = pieceWeightGrams,
    )

    fun Product.toUpdateProductRequest(
        priceRubles: Double? = null,
        unit: String = "100G",
        regionId: RegionId? = null,
    ): UpdateProductRequest = UpdateProductRequest(
        productId = id.raw,
        name = name,
        barcode = barcode.orEmpty(),
        category = category,
        nutrition = CatalogNutritionFactsProto(
            caloriesPer100g = nutritionPer100g.calories,
            proteinsPer100g = nutritionPer100g.proteins,
            fatsPer100g = nutritionPer100g.fats,
            carbsPer100g = nutritionPer100g.carbs,
        ),
        visibility = when (visibility) {
            ContentVisibility.PUBLIC -> "PUBLIC"
            ContentVisibility.LINK_ONLY -> "LINK_ONLY"
            ContentVisibility.PRIVATE -> "PRIVATE"
            ContentVisibility.UNSPECIFIED -> ""
        },
        description = description.orEmpty(),
        manufacturer = manufacturer.orEmpty(),
        country = country.orEmpty(),
        shelfLife = shelfLife.orEmpty(),
        storageConditions = storageConditions.orEmpty(),
        price = priceRubles,
        currency = Money.CURRENCY_RUB,
        unit = unit,
        regionId = regionId?.raw.orEmpty(),
        tagSelection = DietTag.codes(tags, extraTags),
        // Ноль говорит серверу, что штуками продукт больше не считают.
        pieceWeightGrams = pieceWeightGrams ?: 0.0,
    )

    fun RegionalPriceItemProto.toDomain(): RegionalPrice = RegionalPrice(
        id = id,
        productId = ProductId(productId),
        regionId = RegionId(regionId),
        price = Price(
            amount = Money.fromRubles(price),
            unit = unit.ifEmpty { "кг" },
        ),
        regionName = regionName,
    )

    fun CatalogNutritionFactsProto.toDomain(): NutritionFacts = NutritionFacts(
        calories = caloriesPer100g,
        proteins = proteinsPer100g,
        fats = fatsPer100g,
        carbs = carbsPer100g,
    )
}
