package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.UserId

/** Изменения дневника клиента тренером: сразу на сервер, чужой дневник на устройстве не хранится. */
interface ClientDiaryRepository {
    /** Повтор после неясного ответа не создаёт вторую запись. */
    suspend fun save(client: UserId, record: MealRecord, isNew: Boolean): Result<Unit>

    suspend fun delete(client: UserId, id: MealRecordId): Result<Unit>
}
