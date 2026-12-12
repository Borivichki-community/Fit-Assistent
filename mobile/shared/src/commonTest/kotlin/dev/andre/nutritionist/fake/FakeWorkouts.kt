package dev.andre.nutritionist.fake

import dev.andre.nutritionist.data.local.dao.ExerciseDao
import dev.andre.nutritionist.data.local.entity.ExerciseRecordEntity
import dev.andre.nutritionist.data.remote.WorkoutRemoteDataSource
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

class FakeExerciseDao : ExerciseDao {
    val rows = MutableStateFlow<Map<String, ExerciseRecordEntity>>(emptyMap())
    private fun all() = rows.value.values

    override fun observeDay(userId: String, day: String): Flow<List<ExerciseRecordEntity>> =
        rows.map { m -> m.values.filter { it.userId == userId && it.day == day && !it.pendingDelete } }
    override suspend fun upsert(entity: ExerciseRecordEntity) { rows.value = rows.value + (entity.id to entity) }
    override suspend fun getById(id: String) = rows.value[id]
    override suspend fun getPending(userId: String) = all().filter { it.userId == userId && (it.pendingSync || it.pendingDelete) }
    override suspend fun getRange(userId: String, from: String, to: String) = all().filter { it.userId == userId && it.day in from..to }
    override suspend fun deleteById(id: String) { rows.value = rows.value - id }
    override suspend fun lastBefore(userId: String, cardId: String, day: String) =
        all().filter { it.userId == userId && it.cardId == cardId && it.day < day && !it.pendingDelete }.maxByOrNull { it.day }
    override suspend fun history(userId: String, cardId: String, limit: Int) =
        all().filter { it.userId == userId && it.cardId == cardId && !it.pendingDelete }.sortedByDescending { it.day }.take(limit)
    override fun observeRange(userId: String, from: String, to: String): Flow<List<ExerciseRecordEntity>> =
        rows.map { m -> m.values.filter { it.userId == userId && it.day in from..to && !it.pendingDelete } }
    override suspend fun delete(userId: String, id: String) = deleteById(id)
}

/** Сервер дневника с тренировками по людям; [online] = false — нет связи. */
class FakeWorkoutRemote : WorkoutRemoteDataSource {
    var online = true
    var me = UserId("me")
    val byUser = mutableMapOf<UserId, MutableMap<String, ExerciseRecord>>()

    private fun <T> net(block: () -> T): Result<T> =
        if (online) Result.success(block()) else Result.failure(DomainError.NetworkUnavailable("offline"))

    private fun of(client: UserId?) = byUser.getOrPut(client ?: me) { mutableMapOf() }

    override suspend fun save(record: ExerciseRecord, client: UserId?) = net { of(client)[record.id.raw] = record }
    override suspend fun delete(id: ExerciseRecordId, client: UserId?) = net { of(client).remove(id.raw); Unit }
    override suspend fun list(from: LocalDate, to: LocalDate, client: UserId?) =
        net { of(client).values.filter { it.day in from..to }.toList() }
}
