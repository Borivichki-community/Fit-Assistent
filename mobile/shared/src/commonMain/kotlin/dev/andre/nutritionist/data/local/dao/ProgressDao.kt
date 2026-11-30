package dev.andre.nutritionist.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import dev.andre.nutritionist.data.local.entity.ProgressEntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgressDao {

    @Query("SELECT * FROM progress_entries WHERE user_id = :userId ORDER BY day DESC")
    fun observe(userId: String): Flow<List<ProgressEntryEntity>>

    @Upsert
    suspend fun upsert(entity: ProgressEntryEntity)

    @Query("SELECT * FROM progress_entries WHERE user_id = :userId AND day = :day LIMIT 1")
    suspend fun find(userId: String, day: String): ProgressEntryEntity?

    @Query("SELECT * FROM progress_entries WHERE user_id = :userId AND sync_status = 'PENDING' ORDER BY day")
    suspend fun getPending(userId: String): List<ProgressEntryEntity>

    @Query("DELETE FROM progress_entries WHERE user_id = :userId AND day = :day")
    suspend fun delete(userId: String, day: String)

    @Query(
        "DELETE FROM progress_entries WHERE user_id = :userId AND sync_status = 'SYNCED' " +
            "AND day BETWEEN :from AND :to",
    )
    suspend fun deleteSynced(userId: String, from: String, to: String)

    /** Замеры других людей — это кэш, его можно удалить. */
    @Query("DELETE FROM progress_entries WHERE sync_status = 'SYNCED' AND user_id != :userId")
    suspend fun deleteSyncedOfOthers(userId: String)

    /** Отправленные замеры. Если день изменили, пока шла отправка, он остаётся в очереди. */
    @Transaction
    suspend fun settle(sent: ProgressEntryEntity, isRemoved: Boolean, syncedStatus: String) {
        if (find(sent.userId, sent.day) != sent) return
        if (isRemoved) delete(sent.userId, sent.day) else upsert(sent.copy(syncStatus = syncedStatus))
    }

    /** Заменяет отправленные замеры за период ответом сервера, не трогая очередь отправки. */
    @Transaction
    suspend fun replaceSynced(userId: String, from: String, to: String, entities: List<ProgressEntryEntity>) {
        val pending = getPending(userId).mapTo(HashSet()) { it.day }
        deleteSynced(userId, from, to)
        entities.filterNot { it.day in pending }.forEach { upsert(it) }
    }
}
