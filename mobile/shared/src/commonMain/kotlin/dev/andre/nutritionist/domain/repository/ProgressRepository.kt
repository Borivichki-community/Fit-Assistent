package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.ProgressEntry
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/** Замеры пользователя: свои или клиента. Всё, что показывается, лежит на устройстве. */
interface ProgressRepository {
    /** Замеры с устройства от новых к старым. */
    fun observe(userId: UserId): Flow<List<ProgressEntry>>

    /** Сохраняет свои замеры на устройстве; на сервер они уйдут, когда будет связь. Пустые убирают день. */
    suspend fun save(userId: UserId, entry: ProgressEntry): Result<Unit>

    /** Забирает замеры с сервера. Ещё не отправленные изменения не перезаписываются. */
    suspend fun refresh(userId: UserId, from: LocalDate, to: LocalDate): Result<Unit>

    suspend fun syncPending(userId: UserId): Result<Unit>
}
