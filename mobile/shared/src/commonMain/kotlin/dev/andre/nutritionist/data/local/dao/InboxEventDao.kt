package dev.andre.nutritionist.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import dev.andre.nutritionist.data.local.entity.InboxEventEntity

@Dao
interface InboxEventDao {

    @Query("SELECT * FROM inbox_events WHERE user_id = :userId AND is_hidden = 0 ORDER BY created_at_epoch DESC")
    suspend fun getVisible(userId: String): List<InboxEventEntity>

    @Query("SELECT event_id FROM inbox_events WHERE user_id = :userId AND is_hidden = 1")
    suspend fun getHiddenIds(userId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(events: List<InboxEventEntity>)

    @Query("DELETE FROM inbox_events WHERE user_id = :userId AND is_hidden = 0")
    suspend fun deleteVisible(userId: String)

    @Query("UPDATE inbox_events SET is_hidden = 1 WHERE user_id = :userId AND event_id IN (:eventIds)")
    suspend fun hide(userId: String, eventIds: List<String>)

    /** Заменяет показываемую копию лентой сервера. Удалённое пользователем, пока шла загрузка, не возвращается. */
    @Transaction
    suspend fun replaceVisible(userId: String, events: List<InboxEventEntity>) {
        val hidden = getHiddenIds(userId).toHashSet()
        deleteVisible(userId)
        upsert(events.filterNot { it.eventId in hidden })
    }
}
