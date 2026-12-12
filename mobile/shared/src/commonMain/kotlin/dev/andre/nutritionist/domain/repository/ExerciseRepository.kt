package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseSet
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/** Упражнения хранятся на устройстве владельца: работают без связи и не уходят на сервер. */
interface ExerciseRepository {
    fun observeDay(day: LocalDate): Flow<List<ExerciseRecord>>

    suspend fun save(record: ExerciseRecord): Result<Unit>

    suspend fun delete(id: ExerciseRecordId): Result<Unit>

    /** Подходы последней тренировки с этой карточкой до [before]; пусто — её ещё не делали. */
    suspend fun lastSets(cardId: ExerciseCardId, before: LocalDate): List<ExerciseSet> = emptyList()

    /** Прошлые тренировки с этой карточкой, новые первыми. */
    suspend fun history(cardId: ExerciseCardId, limit: Int = 50): List<ExerciseRecord> = emptyList()

    /** Упражнения за дни с [from] по [to] включительно. */
    fun observeRange(from: LocalDate, to: LocalDate): Flow<List<ExerciseRecord>> = kotlinx.coroutines.flow.flowOf(emptyList())

    /** Запись тренировки по номеру; null — её нет. */
    suspend fun getRecord(id: ExerciseRecordId): ExerciseRecord? = null

    /** Досылает на сервер дневника записи и удаления, сделанные без связи. */
    suspend fun syncPending(): Result<Unit> = Result.success(Unit)
}
