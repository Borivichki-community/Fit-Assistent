package dev.andre.nutritionist.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

@Entity(tableName = "favorite_products", primaryKeys = ["owner_id", "id"])
data class FavoriteProductEntity(
    val id: String,
    @ColumnInfo(name = "product_id") val productId: String,
    val name: String,
    val category: String,
    val calories: Double,
    val proteins: Double,
    val fats: Double,
    val carbs: Double,
    @ColumnInfo(name = "price_amount_minor") val priceAmountMinor: Long? = null,
    @ColumnInfo(name = "saved_at") val savedAt: Long,
    val barcode: String? = null,
    val description: String? = null,
    val manufacturer: String? = null,
    val country: String? = null,
    @ColumnInfo(name = "shelf_life") val shelfLife: String? = null,
    @ColumnInfo(name = "storage_conditions") val storageConditions: String? = null,
    @ColumnInfo(name = "author_id") val authorId: String? = null,
    @ColumnInfo(name = "visibility", defaultValue = "'PUBLIC'") val visibility: String = "PUBLIC",
    @ColumnInfo(name = "is_verified", defaultValue = "0") val isVerified: Boolean = false,
    @ColumnInfo(name = "price_unit", defaultValue = "'100G'") val priceUnit: String = "100G",
    @ColumnInfo(name = "currency", defaultValue = "'RUB'") val currency: String = "RUB",
    @ColumnInfo(name = "tags", defaultValue = "''") val tags: String = "",
    @ColumnInfo(name = "image_id") val imageId: String? = null,
    @ColumnInfo(name = "origin_id") val originId: String? = null,
    @ColumnInfo(name = "piece_weight_grams") val pieceWeightGrams: Double? = null,
    /** Чей это список: на одном телефоне может быть несколько аккаунтов. */
    @ColumnInfo(name = "owner_id", defaultValue = "''") val ownerId: String = "",
)
