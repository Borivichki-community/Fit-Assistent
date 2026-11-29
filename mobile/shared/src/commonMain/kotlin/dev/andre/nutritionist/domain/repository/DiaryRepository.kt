package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.TimeZone

interface DiaryRepository {
    suspend fun addEntry(record: MealRecord): Result<MealRecord>
    suspend fun updateEntry(record: MealRecord): Result<MealRecord>
    suspend fun getEntryById(id: MealRecordId): MealRecord?
    fun observeDailyRecords(fromEpochMs: Long, toEpochMs: Long): Flow<List<MealRecord>>
    suspend fun getDailyRecords(fromEpochMs: Long, toEpochMs: Long): Result<List<MealRecord>>
    suspend fun getRange(
        fromIso: String,
        untilIso: String,
        targetUserId: UserId? = null,
        timeZone: String = TimeZone.currentSystemDefault().id,
    ): Result<List<MealRecord>>
    suspend fun getPendingRecords(): List<MealRecord>
    suspend fun syncPendingRecords(): Result<Int>

    /** Записи, которые не удалось отправить за отведённые попытки. */
    suspend fun getFailedRecords(): List<MealRecord> = emptyList()

    /** Возвращает неотправленные записи в очередь с прежними ключами идемпотентности и синхронизирует. */
    suspend fun retryFailedRecords(): Result<Int> = syncPendingRecords()
    suspend fun deleteEntry(id: MealRecordId): Result<Unit>

    /**
     * Вызывается при открытии дневника: возвращает владельцу записи старой схемы, подтверждённые сервером,
     * и снова ставит в очередь отправку, если у него остались неотправленные записи.
     */
    suspend fun resumeOwnRecords() {}
}
