package dev.andre.nutritionist.domain.model

data class Product(
    val id: ProductId,
    val name: String,
    val barcode: String? = null,
    val category: String,
    val nutritionPer100g: NutritionFacts,
    val prices: List<RegionalPrice> = emptyList(),
    val authorId: UserId? = null,
    val visibility: ContentVisibility = ContentVisibility.PUBLIC,
    val description: String? = null,
    val manufacturer: String? = null,
    val country: String? = null,
    val shelfLife: String? = null,
    val storageConditions: String? = null,
    val isVerified: Boolean = false,
    val tags: Set<DietTag> = emptySet(),
    val extraTags: ExtraTags = ExtraTags.NONE,
    /** Отметки читателей; известны только у карточки, пришедшей с сервера. */
    val likesCount: Int = 0,
    val copiesCount: Int = 0,
    val imageId: ImageId? = null,
    /** Карточка, копией которой является эта; null у самостоятельной. */
    val originId: ProductId? = null,
    /** Вес одной штуки (яйца, ломтика, упаковки); null у того, что считают только граммами. */
    val pieceWeightGrams: Double? = null,
)
