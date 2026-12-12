package dev.andre.nutritionist.data.remote

import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate

/**
 * Тренировки дня на сервере дневника. [client] == null — свои; иначе дневник клиента, который тренер видит
 * и правит по доступу к дневнику. Ошибки приходят как [dev.andre.nutritionist.domain.error.DomainError].
 */
interface WorkoutRemoteDataSource {
    suspend fun save(record: ExerciseRecord, client: UserId? = null): Result<Unit>

    suspend fun delete(id: ExerciseRecordId, client: UserId? = null): Result<Unit>

    suspend fun list(from: LocalDate, to: LocalDate, client: UserId? = null): Result<List<ExerciseRecord>>
}
