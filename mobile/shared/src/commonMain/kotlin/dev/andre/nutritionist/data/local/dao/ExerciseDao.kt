package dev.andre.nutritionist.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.andre.nutritionist.data.local.entity.ExerciseRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {

    @Query("SELECT * FROM exercise_records WHERE user_id = :userId AND day = :day AND pending_delete = 0 ORDER BY name")
    fun observeDay(userId: String, day: String): Flow<List<ExerciseRecordEntity>>

    @Upsert
    suspend fun upsert(entity: ExerciseRecordEntity)

    @Query("SELECT * FROM exercise_records WHERE id = :id")
    suspend fun getById(id: String): ExerciseRecordEntity?

    @Query("SELECT * FROM exercise_records WHERE user_id = :userId AND (pending_sync = 1 OR pending_delete = 1)")
    suspend fun getPending(userId: String): List<ExerciseRecordEntity>

    /** Все записи периода, включая ждущие отправки: по ним сверяется ответ сервера. */
    @Query("SELECT * FROM exercise_records WHERE user_id = :userId AND day >= :from AND day <= :to")
    suspend fun getRange(userId: String, from: String, to: String): List<ExerciseRecordEntity>

    @Query("DELETE FROM exercise_records WHERE id = :id")
    suspend fun deleteById(id: String)

    /** Последняя тренировка с этой карточкой до [day]: её веса предлагаются снова. */
    @Query(
        "SELECT * FROM exercise_records WHERE user_id = :userId AND card_id = :cardId AND day < :day AND pending_delete = 0 " +
            "ORDER BY day DESC LIMIT 1",
    )
    suspend fun lastBefore(userId: String, cardId: String, day: String): ExerciseRecordEntity?

    /** Все тренировки с этой карточкой, новые первыми: история и рекорды. */
    @Query("SELECT * FROM exercise_records WHERE user_id = :userId AND card_id = :cardId AND pending_delete = 0 ORDER BY day DESC LIMIT :limit")
    suspend fun history(userId: String, cardId: String, limit: Int): List<ExerciseRecordEntity>

    /** Упражнения за дни с [from] по [to] включительно (даты ISO): неделя нагрузки. */
    @Query("SELECT * FROM exercise_records WHERE user_id = :userId AND day >= :from AND day <= :to AND pending_delete = 0 ORDER BY day")
    fun observeRange(userId: String, from: String, to: String): Flow<List<ExerciseRecordEntity>>

    @Query("DELETE FROM exercise_records WHERE user_id = :userId AND id = :id")
    suspend fun delete(userId: String, id: String)
}
