package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/** Упражнения хранятся на устройстве владельца: работают без связи и не уходят на сервер. */
interface ExerciseRepository {
    fun observeDay(day: LocalDate): Flow<List<ExerciseRecord>>

    suspend fun save(record: ExerciseRecord): Result<Unit>

    suspend fun delete(id: ExerciseRecordId): Result<Unit>
}
