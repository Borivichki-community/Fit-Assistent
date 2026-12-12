package dev.andre.nutritionist.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import dev.andre.nutritionist.data.local.entity.CoachCoverEntity

@Dao
interface CoachCoverDao {
    @Query("SELECT * FROM coach_covers WHERE userId = :userId LIMIT 1")
    suspend fun get(userId: String): CoachCoverEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: CoachCoverEntity)

    /** Отмечает отправленным, только если пока шла отправка фон не выбрали заново. */
    @Query("UPDATE coach_covers SET cover = :sent, pendingPicture = NULL, pendingSync = 0 WHERE userId = :userId AND cover = :chosen")
    suspend fun markSent(userId: String, chosen: String, sent: String): Int
}
