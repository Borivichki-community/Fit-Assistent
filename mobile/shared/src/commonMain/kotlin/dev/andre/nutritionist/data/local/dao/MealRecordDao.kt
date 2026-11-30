package dev.andre.nutritionist.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import dev.andre.nutritionist.data.local.entity.MealRecordEntity
import kotlinx.coroutines.flow.Flow

/**
 * Все выборки и изменения ограничены владельцем [MealRecordEntity.userId]: на одном устройстве могут
 * работать разные аккаунты.
 */
@Dao
interface MealRecordDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: MealRecordEntity)

    /** Единственный запрос без владельца: нужен лишь чтобы понять, пустая ли установка. */
    @Query("SELECT COUNT(*) FROM meal_records")
    suspend fun countAllIncludingDeleted(): Int

    @Query("SELECT * FROM meal_records WHERE user_id = :userId AND id = :id LIMIT 1")
    suspend fun getById(userId: String, id: String): MealRecordEntity?

    @Query("SELECT * FROM meal_records WHERE user_id = :userId AND sync_status = 'PENDING' AND is_deleted = 0")
    suspend fun getPendingRecords(userId: String): List<MealRecordEntity>

    @Query("SELECT * FROM meal_records WHERE user_id = :userId AND is_deleted = 1 AND sync_status = 'DELETED_PENDING'")
    suspend fun getPendingDeletedRecords(userId: String): List<MealRecordEntity>

    @Query("SELECT * FROM meal_records WHERE user_id = :userId AND sync_status = 'FAILED'")
    suspend fun getFailedRecords(userId: String): List<MealRecordEntity>

    @Query(
        "UPDATE meal_records SET sync_status = 'PENDING' " +
            "WHERE user_id = :userId AND sync_status = 'FAILED' AND is_deleted = 0",
    )
    suspend fun requeueFailed(userId: String)

    @Query(
        "UPDATE meal_records SET sync_status = 'DELETED_PENDING' " +
            "WHERE user_id = :userId AND sync_status = 'FAILED' AND is_deleted = 1",
    )
    suspend fun requeueFailedDeletes(userId: String)

    @Query("UPDATE meal_records SET sync_status = :status WHERE user_id = :userId AND id = :id")
    suspend fun updateSyncStatus(userId: String, id: String, status: String)

    @Query("UPDATE meal_records SET is_deleted = 1, sync_status = :status WHERE user_id = :userId AND id = :id")
    suspend fun markAsDeleted(userId: String, id: String, status: String = "DELETED_PENDING")

    /** Отмечает отправленную запись. Удалённую, пока шла отправка, не трогает: удаление ещё предстоит отправить. */
    @Query("UPDATE meal_records SET sync_status = 'SYNCED' WHERE user_id = :userId AND id = :id AND is_deleted = 0")
    suspend fun markSynced(userId: String, id: String)

    /** Все локально удалённые записи, в том числе те, чьё удаление пока не удалось отправить. */
    @Query("SELECT id FROM meal_records WHERE user_id = :userId AND is_deleted = 1")
    suspend fun getDeletedIds(userId: String): List<String>

    @Query(
        "SELECT * FROM meal_records WHERE user_id = :userId AND is_deleted = 0 " +
            "AND recorded_at_epoch BETWEEN :fromEpoch AND :toEpoch ORDER BY recorded_at_epoch ASC",
    )
    fun getDailyRecordsFlow(userId: String, fromEpoch: Long, toEpoch: Long): Flow<List<MealRecordEntity>>

    @Query(
        "SELECT * FROM meal_records WHERE user_id = :userId AND is_deleted = 0 " +
            "AND recorded_at_epoch BETWEEN :fromEpoch AND :toEpoch ORDER BY recorded_at_epoch ASC",
    )
    suspend fun getDailyRecords(userId: String, fromEpoch: Long, toEpoch: Long): List<MealRecordEntity>

    @Query("DELETE FROM meal_records WHERE user_id = :userId AND id = :id")
    suspend fun deletePermanently(userId: String, id: String)

    /** Записи из старой схемы, владелец которых пока неизвестен. */
    @Query("SELECT * FROM meal_records WHERE user_id = ''")
    suspend fun getUnownedRecords(): List<MealRecordEntity>

    /** Присваивает записи без владельца: только те, что сервер вернул самому пользователю. */
    @Query("UPDATE meal_records SET user_id = :userId WHERE user_id = '' AND id IN (:ids)")
    suspend fun claimUnowned(userId: String, ids: List<String>)
}
