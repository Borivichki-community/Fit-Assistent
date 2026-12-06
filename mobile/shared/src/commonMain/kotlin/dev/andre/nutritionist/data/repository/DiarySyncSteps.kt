package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.MealRecordDao
import dev.andre.nutritionist.data.local.entity.MealRecordEntity
import dev.andre.nutritionist.data.mapper.MealRecordEntityMapper.toDomain
import dev.andre.nutritionist.data.remote.DiaryRemoteDataSource
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId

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
 * Отправляет отложенную локальную запись и помечает её синхронизированной.
 *
 * Бывает «сиротская» запись: сервер не принимает её как новую (идентификатор или ключ уже заняты) и при этом
 * не находит для правки у этого пользователя, поэтому прежние повторы никогда не заканчивались. Такая запись
 * переиздаётся под новым идентификатором и ключом и отправляется заново; содержимое сохраняется.
 */
suspend fun DiaryRemoteDataSource.pushPendingEntity(
    dao: MealRecordDao,
    owner: String,
    entity: MealRecordEntity,
): Result<MealRecord> {
    val result = pushPendingRecord(entity.toDomain())
    if (result.exceptionOrNull() !is DomainError.NotFound) {
        if (result.isSuccess) dao.markSynced(owner, entity.id)
        return result
    }
    val fresh = entity.copy(id = MealRecordId.generate().raw, idempotencyKey = IdempotencyKey.generate().raw)
    dao.deletePermanently(owner, entity.id)
    dao.insert(fresh)
    val retried = pushPendingRecord(fresh.toDomain())
    if (retried.isSuccess) dao.markSynced(owner, fresh.id)
    return retried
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
