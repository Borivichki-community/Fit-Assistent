package dev.andre.nutritionist.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.andre.nutritionist.data.local.entity.ExerciseCardEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseCardDao {
    @Query("SELECT * FROM exercise_cards WHERE pending_delete = 0 ORDER BY CASE WHEN author_type = 'SYSTEM' THEN 0 ELSE 1 END, title")
    fun observeAll(): Flow<List<ExerciseCardEntity>>

    @Query("SELECT * FROM exercise_cards WHERE pending_delete = 0")
    suspend fun getAllOnce(): List<ExerciseCardEntity>

    @Query("SELECT * FROM exercise_cards WHERE id = :id")
    suspend fun getById(id: String): ExerciseCardEntity?

    @Query("SELECT * FROM exercise_cards WHERE pending_sync = 1 OR pending_delete = 1 OR favorite_pending = 1")
    suspend fun getPending(): List<ExerciseCardEntity>

    @Upsert
    suspend fun upsert(entity: ExerciseCardEntity)

    @Upsert
    suspend fun upsertAll(entities: List<ExerciseCardEntity>)

    @Query("DELETE FROM exercise_cards WHERE id = :id")
    suspend fun delete(id: String)
}
