package dev.andre.nutritionist.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.andre.nutritionist.data.local.entity.DeviceProductEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceProductDao {

    @Query("SELECT * FROM device_products ORDER BY saved_at DESC")
    fun observeAll(): Flow<List<DeviceProductEntity>>

    @Upsert
    suspend fun upsert(entity: DeviceProductEntity)

    @Query("SELECT * FROM device_products WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DeviceProductEntity?

    @Query("DELETE FROM device_products WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM device_products WHERE sync_status = 'PENDING' AND author_id = :authorId ORDER BY saved_at")
    suspend fun getPending(authorId: String): List<DeviceProductEntity>

    @Query(
        "SELECT * FROM device_products WHERE origin_id = :originId AND author_id = :authorId " +
            "ORDER BY saved_at DESC LIMIT 1",
    )
    suspend fun findCopy(originId: String, authorId: String): DeviceProductEntity?

    @Query("SELECT origin_id FROM device_products WHERE origin_id IS NOT NULL AND author_id = :authorId")
    fun observeCopiedOrigins(authorId: String): Flow<List<String>>

    /** Снимки и отправленные карточки других людей — это кэш, его можно удалить. */
    @Query(
        "DELETE FROM device_products WHERE sync_status = 'SYNCED' " +
            "AND (author_id IS NULL OR author_id != :userId)",
    )
    suspend fun deleteSyncedOfOthers(userId: String)
}
