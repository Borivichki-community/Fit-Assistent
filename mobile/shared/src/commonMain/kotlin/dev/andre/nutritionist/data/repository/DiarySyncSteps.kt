package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.remote.DiaryRemoteDataSource
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.MealRecord

/*
 * Шаги синхронизации дневника, общие для репозитория и фонового воркера: правила повтора не должны расходиться.
 */

/**
 * Отправляет отложенную запись с сохранённым `idempotencyKey`.
 * Если сервер уже знает запись (повтор после обрыва связи или более поздняя правка), доводит её до локальной версии.
 */
suspend fun DiaryRemoteDataSource.pushPendingRecord(record: MealRecord): Result<MealRecord> {
    val added = addEntry(record)
    val remote = added.getOrNull()
    val isOutdated = remote != null && remote.id == record.id && (
        remote.weightGrams != record.weightGrams ||
            remote.mealType != record.mealType ||
            remote.sourceId != record.sourceId ||
            remote.nameSnapshot != record.nameSnapshot
        )
    return if (isOutdated || added.exceptionOrNull() is DomainError.Conflict) updateEntry(record) else added
}

/**
 * Удаляет запись на сервере. Если там её нет и быть не может (не найдена или идентификатор не принят),
 * удаление считается выполненным: иначе локальная отметка удаления повторялась бы бесконечно.
 */
suspend fun DiaryRemoteDataSource.deletePendingRecord(entryId: String): Result<Unit> {
    val deleted = deleteMeal(entryId)
    val error = deleted.exceptionOrNull()
    val isAbsent = error is DomainError.NotFound ||
        (error is DomainError.ValidationError && error.field == "argument")
    return if (isAbsent) Result.success(Unit) else deleted
}
