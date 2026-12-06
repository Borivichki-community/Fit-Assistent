package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.ExerciseDao
import dev.andre.nutritionist.data.local.entity.ExerciseRecordEntity
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.model.ExerciseSource
import dev.andre.nutritionist.domain.repository.ExerciseRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

class ExerciseRepositoryImpl(
    private val dao: ExerciseDao,
    private val dispatchers: CoroutineDispatchers,
    private val userIdProvider: UserIdProvider,
) : ExerciseRepository {

    override fun observeDay(day: LocalDate): Flow<List<ExerciseRecord>> {
        val owner = userIdProvider.getUserId()?.raw ?: return emptyFlow()
        return dao.observeDay(owner, day.toString())
            .map { rows -> rows.mapNotNull { it.toDomain() } }
            .flowOn(dispatchers.io)
    }

    override suspend fun save(record: ExerciseRecord): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            val owner = requireNotNull(userIdProvider.getUserId()) { "Войдите в аккаунт" }.raw
            dao.upsert(
                ExerciseRecordEntity(
                    id = record.id.raw,
                    userId = owner,
                    day = record.day.toString(),
                    name = record.name,
                    minutes = record.minutes,
                    caloriesBurned = record.caloriesBurned,
                    source = record.source.name,
                ),
            )
        }.onFailure { if (it is CancellationException) throw it }
    }

    override suspend fun delete(id: ExerciseRecordId): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            val owner = requireNotNull(userIdProvider.getUserId()) { "Войдите в аккаунт" }.raw
            dao.delete(owner, id.raw)
        }.onFailure { if (it is CancellationException) throw it }
    }

    private fun ExerciseRecordEntity.toDomain(): ExerciseRecord? {
        val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return null
        return ExerciseRecord(
            id = ExerciseRecordId(id),
            day = date,
            name = name,
            minutes = minutes,
            caloriesBurned = caloriesBurned,
            source = ExerciseSource.entries.firstOrNull { it.name == source } ?: ExerciseSource.MANUAL,
        )
    }
}
