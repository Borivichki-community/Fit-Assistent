package dev.andre.nutritionist.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import dev.andre.nutritionist.data.local.entity.CatalogSearchEntryEntity

@Dao
interface CatalogSearchHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: CatalogSearchEntryEntity)

    @Query("SELECT * FROM catalog_search_history WHERE user_id = :userId ORDER BY searched_at DESC, rowid DESC")
    suspend fun recent(userId: String): List<CatalogSearchEntryEntity>

    @Query(
        """
        DELETE FROM catalog_search_history
        WHERE user_id = :userId AND normalized_query NOT IN (
            SELECT normalized_query FROM catalog_search_history WHERE user_id = :userId
            ORDER BY searched_at DESC, rowid DESC LIMIT :limit
        )
        """,
    )
    suspend fun trim(userId: String, limit: Int)

    @Query("DELETE FROM catalog_search_history WHERE user_id = :userId")
    suspend fun clear(userId: String)

    @Transaction
    suspend fun saveRecent(entry: CatalogSearchEntryEntity, limit: Int) {
        upsert(entry)
        trim(entry.userId, limit)
    }
}
