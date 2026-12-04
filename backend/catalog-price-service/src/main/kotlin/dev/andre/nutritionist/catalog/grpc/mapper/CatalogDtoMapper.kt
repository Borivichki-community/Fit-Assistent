package dev.andre.nutritionist.catalog.grpc.mapper

import com.budgetntr.proto.catalog.v1.NutritionFacts
import com.budgetntr.proto.catalog.v1.ProductItem
import com.budgetntr.proto.catalog.v1.RegionalPriceItem
import com.google.protobuf.Timestamp
import dev.andre.nutritionist.catalog.persistence.entity.ProductEntity
import dev.andre.nutritionist.catalog.persistence.entity.RegionalPriceEntity
import java.time.Instant
import java.util.UUID

fun Instant.toProtoTimestamp(): Timestamp =
    Timestamp
        .newBuilder()
        .setSeconds(epochSecond)
        .setNanos(nano)
        .build()

fun RegionalPriceEntity.toProto(): RegionalPriceItem =
    RegionalPriceItem
        .newBuilder()
        .setId(id.toString())
        .setProductId(product.id.toString())
        .setRegionId(region.id.toString())
        .setRegionName(region.name)
        .setPrice(price.toDouble())
        .setCurrency(currency)
        .setUnit(unit)
        .setUpdatedAt(updatedAt.toProtoTimestamp())
        .build()

/** Цены включённых регионов. Выбранный раньше и выключенный с тех пор регион равносилен «все регионы». */
private fun Collection<RegionalPriceEntity>.shownFor(regionId: UUID?): List<RegionalPriceEntity> {
    val offered = filter { it.region.isActive }
    val isRetired = any { it.region.id == regionId && !it.region.isActive }
    return if (regionId == null || isRetired) offered else offered.filter { it.region.id == regionId }
}

fun ProductEntity.toProto(regionFilterId: UUID? = null): ProductItem {
    val builder =
        ProductItem
            .newBuilder()
            .setId(id.toString())
            .setName(name)
            .setBarcode(barcode ?: "")
            .setCategory(category)
            .setNutrition(
                NutritionFacts
                    .newBuilder()
                    .setCaloriesPer100G(caloriesPer100g.toDouble())
                    .setProteinsPer100G(proteinsPer100g.toDouble())
                    .setFatsPer100G(fatsPer100g.toDouble())
                    .setCarbsPer100G(carbsPer100g.toDouble())
                    .build(),
            ).setVersion(version)
            .setCreatedAt(createdAt.toProtoTimestamp())
            .setAuthorId(authorId ?: "")
            .setVisibility(visibility)
            .setDescription(description ?: "")
            .setManufacturer(manufacturer ?: "")
            .setCountry(country ?: "")
            .setShelfLife(shelfLife ?: "")
            .setStorageConditions(storageConditions ?: "")
            .setIsVerified(isVerified)
            .setImageId(imageId?.toString().orEmpty())
            .setLikesCount(likesCount)
            .setCopiesCount(copiesCount)
            .setOriginProductId(originProductId?.toString().orEmpty())

    pieceWeightGrams?.let { builder.setPieceWeightGrams(it.toDouble()) }

    val shownPrices = if (org.hibernate.Hibernate.isInitialized(prices)) prices.shownFor(regionFilterId) else emptyList()
    builder.addAllPrices(shownPrices.map { it.toProto() })
    if (org.hibernate.Hibernate.isInitialized(tags)) {
        builder.addAllTags(tags.sorted())
    }

    return builder.build()
}
