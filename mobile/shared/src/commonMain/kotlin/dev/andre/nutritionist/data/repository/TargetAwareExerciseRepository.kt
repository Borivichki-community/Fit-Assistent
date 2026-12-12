package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.remote.WorkoutRemoteDataSource
import dev.andre.nutritionist.domain.coaching.DiaryWriteTarget
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.model.ExerciseSet
import dev.andre.nutritionist.domain.repository.ExerciseRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Пока тренер работает с дневником клиента, тренировки читаются, записываются, правятся и удаляются в дневнике
 * клиента на сервере — теми же экранами, что свои. В остальное время это свои тренировки на телефоне.
 */
class TargetAwareExerciseRepository(
    private val own: ExerciseRepository,
    private val target: DiaryWriteTarget,
    private val remote: WorkoutRemoteDataSource?,
) : ExerciseRepository by own {

    private fun client() = target.current.value?.takeIf { remote != null }

    override fun observeDay(day: LocalDate): Flow<List<ExerciseRecord>> {
        val client = client() ?: return own.observeDay(day)
        return flow { emit(requireNotNull(remote).list(day, day, client.clientId).getOrThrow()) }
    }

    override suspend fun save(record: ExerciseRecord): Result<Unit> {
        val client = client() ?: return own.save(record)
        return requireNotNull(remote).save(record, client.clientId).onSuccess {
            if (client.editingWorkout?.id == record.id) target.writeForClient(client.copy(editingWorkout = record))
        }
    }

    override suspend fun delete(id: ExerciseRecordId): Result<Unit> {
        val client = client() ?: return own.delete(id)
        return requireNotNull(remote).delete(id, client.clientId)
    }

    override suspend fun getRecord(id: ExerciseRecordId): ExerciseRecord? {
        val client = client() ?: return own.getRecord(id)
        return client.editingWorkout?.takeIf { it.id == id }
    }

    /** Прошлые веса клиента: по его тренировкам за последние месяцы. */
    override suspend fun lastSets(cardId: ExerciseCardId, before: LocalDate): List<ExerciseSet> {
        val client = client() ?: return own.lastSets(cardId, before)
        return clientHistory(client.clientId, cardId, before).firstOrNull { it.day < before }?.sets.orEmpty()
    }

    override suspend fun history(cardId: ExerciseCardId, limit: Int): List<ExerciseRecord> {
        val client = client() ?: return own.history(cardId, limit)
        return clientHistory(client.clientId, cardId, null).take(limit)
    }

    private suspend fun clientHistory(
        clientId: dev.andre.nutritionist.domain.model.UserId,
        cardId: ExerciseCardId,
        before: LocalDate?,
    ): List<ExerciseRecord> {
        val to = before ?: kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val from = to.minus(HISTORY_DAYS, DateTimeUnit.DAY)
        return requireNotNull(remote).list(from, to, clientId).getOrNull().orEmpty()
            .filter { it.cardId == cardId && it.sets.isNotEmpty() }
            .sortedByDescending { it.day }
    }

    private companion object {
        const val HISTORY_DAYS = 180
    }
}
