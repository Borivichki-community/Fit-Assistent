package dev.andre.nutritionist.data.repository

import com.budgetntr.proto.diary.v1.DeleteMealRequest
import dev.andre.nutritionist.data.mapper.DiaryDtoMapper.toAddEntryRequest
import dev.andre.nutritionist.data.mapper.DiaryDtoMapper.toUpdateEntryRequest
import dev.andre.nutritionist.data.remote.grpc.DiaryGrpcServiceClient
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.ClientDiaryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

class ClientDiaryRepositoryImpl(
    private val client: DiaryGrpcServiceClient,
    private val dispatchers: CoroutineDispatchers,
    private val errorMapper: (Throwable) -> Throwable = { it },
) : ClientDiaryRepository {

    override suspend fun save(client: UserId, record: MealRecord, isNew: Boolean): Result<Unit> {
        if (!isNew) return update(client, record)
        val added = call {
            this.client.addEntry(record.toAddEntryRequest().copy(targetUserId = client.raw), record.idempotencyKey.raw)
        }
        // Запись уже дошла в прошлый раз, но ответ потерялся: досылаются только изменения.
        return if (added.exceptionOrNull() is DomainError.Conflict) update(client, record) else added
    }

    override suspend fun delete(client: UserId, id: MealRecordId): Result<Unit> {
        val deleted = call { this.client.deleteMeal(DeleteMealRequest(entryId = id.raw, targetUserId = client.raw)) }
        return if (deleted.exceptionOrNull() is DomainError.NotFound) Result.success(Unit) else deleted
    }

    private suspend fun update(client: UserId, record: MealRecord): Result<Unit> = call {
        this.client.updateEntry(
            record.toUpdateEntryRequest().copy(targetUserId = client.raw),
            IdempotencyKey.generate().raw,
        )
    }

    private suspend fun call(block: suspend () -> Any): Result<Unit> = withContext(dispatchers.io) {
        try {
            block()
            Result.success(Unit)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Throwable) {
            Result.failure(errorMapper(failure))
        }
    }
}
