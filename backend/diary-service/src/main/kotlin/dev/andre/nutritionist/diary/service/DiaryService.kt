package dev.andre.nutritionist.diary.service

import dev.andre.nutritionist.diary.domain.calculator.DiaryNutritionAggregator
import dev.andre.nutritionist.diary.domain.model.AddEntryCommand
import dev.andre.nutritionist.diary.domain.model.CostSnapshot
import dev.andre.nutritionist.diary.domain.model.DailyEntries
import dev.andre.nutritionist.diary.domain.model.DiaryEntry
import dev.andre.nutritionist.diary.domain.model.DiaryEntryId
import dev.andre.nutritionist.diary.domain.model.NutritionSummary
import dev.andre.nutritionist.diary.domain.model.UpdateEntryCommand
import dev.andre.nutritionist.diary.domain.model.UserId
import dev.andre.nutritionist.diary.domain.repository.DiaryRepository
import dev.andre.nutritionist.diary.outbox.DiaryOutboxRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import kotlin.time.Instant

@Service
class DiaryService(
    private val repository: DiaryRepository,
    private val outbox: DiaryOutboxRepository,
) {
    @Transactional(propagation = Propagation.MANDATORY)
    fun addEntry(
        command: AddEntryCommand,
        traceparent: String? = null,
    ): DiaryEntry {
        validatePayload(command.nameSnapshot, command.weightGrams, command.nutrition, command.cost)
        val entry = repository.add(command)
        outbox.append(entry, traceparent)
        return entry
    }

    @Transactional(propagation = Propagation.MANDATORY)
    fun updateEntry(command: UpdateEntryCommand): DiaryEntry {
        validatePayload(command.nameSnapshot, command.weightGrams, command.nutrition, command.cost)
        return repository.update(command)
            ?: throw NoSuchElementException("Diary entry not found")
    }

    private fun validatePayload(
        nameSnapshot: String,
        weightGrams: Double,
        nutrition: NutritionSummary,
        cost: CostSnapshot?,
    ) {
        require(nameSnapshot.isNotBlank() && nameSnapshot.length <= 255) { "Invalid name_snapshot" }
        require(weightGrams.isFinite() && weightGrams > 0 && weightGrams <= 9_999_999.999) {
            "Invalid weight_grams"
        }
        require(nutrition.calories in 0..99_999) { "Invalid calories" }
        listOf(nutrition.proteins, nutrition.fats, nutrition.carbs).forEach {
            require(it.isFinite() && it in 0.0..9_999.99) { "Invalid nutrition value" }
        }
        cost?.let { c ->
            require(c.total.amountMinor in 0..9_999_999_999L) { "Invalid total cost" }
            require((c.unitPrice == null) == (c.priceBasisMilligrams == null)) { "Incomplete price basis" }
            c.unitPrice?.let { require(it.amountMinor >= 0) { "Invalid unit price" } }
            c.priceBasisMilligrams?.let { require(it > 0) { "Invalid price basis" } }
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    fun deleteMeal(
        userId: UserId,
        entryId: DiaryEntryId,
    ) {
        if (!repository.delete(userId, entryId)) {
            throw NoSuchElementException("Diary entry not found")
        }
    }

    @Transactional(readOnly = true)
    fun getDay(
        userId: UserId,
        from: Instant,
        until: Instant,
    ): DailyEntries = DiaryNutritionAggregator.aggregate(getRange(userId, from, until))

    @Transactional(readOnly = true)
    fun getRange(
        userId: UserId,
        from: Instant,
        until: Instant,
    ): List<DiaryEntry> {
        require(from < until) { "Invalid date range" }
        return repository.getRange(userId, from, until)
    }
}
