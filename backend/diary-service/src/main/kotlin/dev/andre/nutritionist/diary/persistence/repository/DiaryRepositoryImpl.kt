package dev.andre.nutritionist.diary.persistence.repository

import dev.andre.nutritionist.diary.domain.model.AddEntryCommand
import dev.andre.nutritionist.diary.domain.model.DiaryEntry
import dev.andre.nutritionist.diary.domain.model.DiaryEntryId
import dev.andre.nutritionist.diary.domain.model.UpdateEntryCommand
import dev.andre.nutritionist.diary.domain.model.UserId
import dev.andre.nutritionist.diary.domain.repository.DiaryRepository
import dev.andre.nutritionist.diary.persistence.mapper.DiaryEntityMapper
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.time.Instant

@Repository
class DiaryRepositoryImpl(
    private val jpaRepository: DiaryJpaRepository,
    private val mapper: DiaryEntityMapper,
) : DiaryRepository {
    override fun add(command: AddEntryCommand): DiaryEntry = mapper.toDomain(jpaRepository.insert(mapper.toEntity(command)))

    override fun update(command: UpdateEntryCommand): DiaryEntry? {
        val entity = jpaRepository.findByUserIdAndId(command.userId, command.entryId) ?: return null
        entity.sourceType = command.sourceType
        entity.sourceId = command.sourceId?.raw
        entity.nameSnapshot = command.nameSnapshot
        val scaledWeight = BigDecimal.valueOf(command.weightGrams).setScale(3, RoundingMode.HALF_UP)
        entity.weightGrams = scaledWeight
        entity.calories = BigDecimal.valueOf(command.nutrition.calories.toLong()).setScale(2)
        entity.proteins = BigDecimal.valueOf(command.nutrition.proteins).setScale(2, RoundingMode.HALF_UP)
        entity.fats = BigDecimal.valueOf(command.nutrition.fats).setScale(2, RoundingMode.HALF_UP)
        entity.carbs = BigDecimal.valueOf(command.nutrition.carbs).setScale(2, RoundingMode.HALF_UP)
        entity.mealType = command.mealType
        entity.recordedAt =
            java.time.Instant.ofEpochSecond(
                command.recordedAt.epochSeconds,
                command.recordedAt.nanosecondsOfSecond.toLong(),
            )
        entity.price =
            command.cost
                ?.total
                ?.amountMinor
                ?.let { BigDecimal.valueOf(it, 2) }
        entity.unitPriceMinor = command.cost?.unitPrice?.amountMinor
        entity.priceBasisMilligrams = command.cost?.priceBasisMilligrams
        entity.foodItemId = command.sourceId?.raw
        entity.foodName = command.nameSnapshot
        entity.quantityGrams = scaledWeight
        return mapper.toDomain(jpaRepository.flushAndRefresh(entity))
    }

    override fun delete(
        userId: UserId,
        entryId: DiaryEntryId,
    ): Boolean = jpaRepository.delete(userId, entryId)

    override fun getRange(
        userId: UserId,
        from: Instant,
        until: Instant,
    ): List<DiaryEntry> = jpaRepository.getRange(userId, from, until).map(mapper::toDomain)
}
