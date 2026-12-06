package dev.andre.nutritionist.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.andre.nutritionist.data.local.entity.ExerciseRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {

    @Query("SELECT * FROM exercise_records WHERE user_id = :userId AND day = :day ORDER BY name")
    fun observeDay(userId: String, day: String): Flow<List<ExerciseRecordEntity>>

    @Upsert
    suspend fun upsert(entity: ExerciseRecordEntity)

    @Query("DELETE FROM exercise_records WHERE user_id = :userId AND id = :id")
    suspend fun delete(userId: String, id: String)
}
