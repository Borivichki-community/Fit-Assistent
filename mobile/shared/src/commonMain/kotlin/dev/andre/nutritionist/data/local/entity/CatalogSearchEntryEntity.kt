package dev.andre.nutritionist.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

@Entity(tableName = "catalog_search_history", primaryKeys = ["user_id", "normalized_query"])
data class CatalogSearchEntryEntity(
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "normalized_query") val normalizedQuery: String,
    val query: String,
    @ColumnInfo(name = "searched_at") val searchedAt: Long,
)
