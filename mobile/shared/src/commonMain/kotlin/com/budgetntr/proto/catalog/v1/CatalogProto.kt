package com.budgetntr.proto.catalog.v1

import com.budgetntr.proto.profile.v1.TimestampProto

data class CatalogNutritionFactsProto(
    val caloriesPer100g: Double = 0.0,
    val proteinsPer100g: Double = 0.0,
    val fatsPer100g: Double = 0.0,
    val carbsPer100g: Double = 0.0,
)

data class RegionalPriceItemProto(
    val id: String = "",
    val productId: String = "",
    val regionId: String = "",
    val price: Double = 0.0,
    val currency: String = "RUB",
    val unit: String = "кг",
    val updatedAt: TimestampProto = TimestampProto(),
    val regionName: String = "",
)

data class ProductItemProto(
    val id: String = "",
    val name: String = "",
    val barcode: String = "",
    val category: String = "",
    val nutrition: CatalogNutritionFactsProto = CatalogNutritionFactsProto(),
    val version: Long = 0L,
    val createdAt: TimestampProto = TimestampProto(),
    val prices: List<RegionalPriceItemProto> = emptyList(),
    val authorId: String = "",
    val visibility: String = "PUBLIC",
    val description: String = "",
    val manufacturer: String = "",
    val country: String = "",
    val shelfLife: String = "",
    val storageConditions: String = "",
    val isVerified: Boolean = false,
    val tags: List<String> = emptyList(),
    val imageId: String = "",
    val likesCount: Int = 0,
    val copiesCount: Int = 0,
    val originProductId: String = "",
    val pieceWeightGrams: Double? = null,
)

data class SearchProductsRequest(
    val query: String = "",
    val category: String = "",
    val minCalories: Double? = null,
    val maxCalories: Double? = null,
    val minProteins: Double? = null,
    val regionId: String? = null,
    val pageSize: Int = 20,
    val pageToken: String = "",
    val maxProteins: Double? = null,
    val sortBy: String? = null,
    val minFats: Double? = null,
    val maxFats: Double? = null,
    val minCarbs: Double? = null,
    val maxCarbs: Double? = null,
    val source: Int = 0,
    val authorId: String? = null,
    val tags: List<String> = emptyList(),
)

data class SearchProductsResponse(
    val products: List<ProductItemProto> = emptyList(),
    val nextPageToken: String = "",
)

data class GetProductRequest(
    val productId: String = "",
    val regionId: String? = null,
)

data class GetProductResponse(
    val product: ProductItemProto = ProductItemProto(),
)

data class AveragePriceItemProto(
    val productId: String = "",
    val averagePrice: Double = 0.0,
    val currency: String = "RUB",
    val regionCount: Int = 0,
    val unit: String = "KG",
)

data class GetAveragePricesRequest(
    val productIds: List<String> = emptyList(),
    val regionId: String? = null,
)

data class GetAveragePricesResponse(
    val prices: List<AveragePriceItemProto> = emptyList(),
)

data class CreateProductRequest(
    val name: String = "",
    val barcode: String = "",
    val category: String = "",
    val nutrition: CatalogNutritionFactsProto = CatalogNutritionFactsProto(),
    val visibility: String = "PRIVATE",
    val description: String = "",
    val manufacturer: String = "",
    val country: String = "",
    val shelfLife: String = "",
    val storageConditions: String = "",
    val price: Double? = null,
    val currency: String = "RUB",
    val unit: String = "100G",
    val regionId: String = "",
    val tags: List<String> = emptyList(),
    val productId: String = "",
    val originProductId: String = "",
    val pieceWeightGrams: Double? = null,
)

data class CreateProductResponse(
    val product: ProductItemProto = ProductItemProto(),
)

data class UpdateProductRequest(
    val productId: String = "",
    val name: String = "",
    val barcode: String = "",
    val category: String = "",
    val nutrition: CatalogNutritionFactsProto = CatalogNutritionFactsProto(),
    val visibility: String = "",
    val description: String = "",
    val manufacturer: String = "",
    val country: String = "",
    val shelfLife: String = "",
    val storageConditions: String = "",
    val price: Double? = null,
    val currency: String = "RUB",
    val unit: String = "100G",
    val regionId: String = "",
    /** null оставляет отметки продукта без изменений. */
    val tagSelection: List<String>? = null,
    val pieceWeightGrams: Double? = null,
)

data class UpdateProductResponse(
    val product: ProductItemProto = ProductItemProto(),
)

data class PublishProductRequest(
    val productId: String = "",
    val visibility: String = "PUBLIC",
)

data class PublishProductResponse(
    val product: ProductItemProto = ProductItemProto(),
)

data class RegionItemProto(
    val id: String = "",
    val name: String = "",
)

class ListRegionsRequest {
    override fun equals(other: Any?): Boolean = other is ListRegionsRequest
    override fun hashCode(): Int = 0
}

data class ListRegionsResponse(
    val regions: List<RegionItemProto> = emptyList(),
)
