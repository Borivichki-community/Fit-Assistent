package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.domain.coaching.DiaryWriteTarget
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.repository.ClientDiaryRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository

/**
 * Пока тренер на экранах дневника клиента, новая запись уходит в дневник клиента, а открытая запись клиента
 * читается, правится и удаляется там же. В остальное время это обычный свой дневник.
 */
class TargetAwareDiaryRepository(
    private val own: DiaryRepository,
    private val target: DiaryWriteTarget,
    private val clientDiary: ClientDiaryRepository?,
) : DiaryRepository by own {

    override suspend fun addEntry(record: MealRecord): Result<MealRecord> {
        val client = target.current.value ?: return own.addEntry(record)
        val diary = clientDiary ?: return Result.failure(IllegalStateException("Дневник клиента недоступен"))
        return diary.save(client.clientId, record, isNew = true).map { record }
    }

    override suspend fun getEntryById(id: MealRecordId): MealRecord? =
        editedClientRecord(id) ?: own.getEntryById(id)

    override suspend fun updateEntry(record: MealRecord): Result<MealRecord> {
        if (editedClientRecord(record.id) == null) return own.updateEntry(record)
        val client = target.current.value ?: return own.updateEntry(record)
        val diary = clientDiary ?: return Result.failure(IllegalStateException("Дневник клиента недоступен"))
        return diary.save(client.clientId, record, isNew = false).map {
            target.writeForClient(client.copy(editing = record))
            record
        }
    }

    override suspend fun deleteEntry(id: MealRecordId): Result<Unit> {
        if (editedClientRecord(id) == null) return own.deleteEntry(id)
        val client = target.current.value ?: return own.deleteEntry(id)
        val diary = clientDiary ?: return Result.failure(IllegalStateException("Дневник клиента недоступен"))
        return diary.delete(client.clientId, id)
    }

    private fun editedClientRecord(id: MealRecordId): MealRecord? =
        target.current.value?.editing?.takeIf { it.id == id }
}
