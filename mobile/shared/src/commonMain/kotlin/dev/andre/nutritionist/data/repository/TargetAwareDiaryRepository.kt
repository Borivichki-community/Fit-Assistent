package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.domain.coaching.DiaryWriteTarget
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.repository.ClientDiaryRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository

/**
 * Новая запись уходит в дневник клиента, пока тренер добавляет ему блюдо из меню «+»; в остальное время это
 * обычный свой дневник. Чтение, правка и удаление своих записей не меняются.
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
}
