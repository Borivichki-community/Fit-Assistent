package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.model.ExerciseCardId
import kotlinx.datetime.toLocalDateTime
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.coroutines.DefaultCoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealPlanDay
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.PlanItemType
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.repository.DiaryRepository
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant

class ApplyMealPlanDayToDiaryUseCase(
    private val diaryRepository: DiaryRepository,
    private val dispatchers: CoroutineDispatchers = DefaultCoroutineDispatchers(),
    /** Упражнения плана записываются в тренировку дня; без репозитория они пропускаются. */
    private val exercises: dev.andre.nutritionist.domain.repository.ExerciseRepository? = null,
    private val timeZone: kotlinx.datetime.TimeZone = kotlinx.datetime.TimeZone.currentSystemDefault(),
) {

    suspend operator fun invoke(
        day: MealPlanDay,
        recordedAt: Instant = Clock.System.now(),
    ): Result<List<MealRecord>> = withContext(dispatchers.io) {
        if (day.items.isEmpty()) {
            return@withContext Result.failure(
                DomainError.ValidationError(field = "items", reason = "Meal plan day must contain at least one item"),
            )
        }

        val invalidItem = day.items.firstOrNull {
            it.weightGrams <= 0.0 || it.weightGrams.isNaN() || it.weightGrams.isInfinite()
        }
        if (invalidItem != null) {
            return@withContext Result.failure(
                DomainError.ValidationError(
                    field = "weightGrams",
                    reason = "Item '${invalidItem.nameSnapshot}' must have positive weight",
                ),
            )
        }

        val savedRecords = ArrayList<MealRecord>(day.items.size)
        try {
            // Упражнения плана — не еда: они становятся тренировкой этого дня (минуты в весе позиции).
            val date = recordedAt.toLocalDateTime(timeZone).date
            for (item in day.items.filter { it.itemType == PlanItemType.EXERCISE }) {
                exercises?.save(
                    dev.andre.nutritionist.domain.model.ExerciseRecord(
                        id = dev.andre.nutritionist.domain.model.ExerciseRecordId.generate(),
                        day = date,
                        name = item.nameSnapshot,
                        minutes = item.weightGrams.toInt().coerceAtLeast(1),
                        caloriesBurned = 0,
                        cardId = item.itemId.takeIf { it.isNotBlank() }?.let(::ExerciseCardId),
                    ),
                )?.getOrElse { error -> return@withContext Result.failure(error) }
            }
            for (item in day.items.filter { it.itemType != PlanItemType.EXERCISE }) {
                val record = item.toMealRecord(recordedAt)
                val addResult = diaryRepository.addEntry(record)
                val saved = addResult.getOrElse { error ->
                    return@withContext Result.failure(error)
                }
                savedRecords.add(saved)
            }
            Result.success(savedRecords)
        } catch (e: CancellationException) {
            throw e
        }
    }

    suspend operator fun invoke(
        plan: MealPlanTemplate,
        dayNumber: Int,
        recordedAt: Instant = Clock.System.now(),
    ): Result<List<MealRecord>> {
        val day = plan.days.firstOrNull { it.dayNumber == dayNumber }
            ?: return Result.failure(
                DomainError.NotFound(entity = "MealPlanDay", id = dayNumber.toString()),
            )
        return invoke(day = day, recordedAt = recordedAt)
    }

    private fun MealPlanItem.toMealRecord(recordedAt: Instant): MealRecord = MealRecord(
        id = MealRecordId.generate(),
        mealType = mealSlot,
        recordedAt = recordedAt,
        sourceType = when (itemType) {
            PlanItemType.RECIPE -> EntrySourceType.RECIPE
            PlanItemType.PRODUCT -> EntrySourceType.PRODUCT
            PlanItemType.UNSPECIFIED, PlanItemType.EXERCISE -> EntrySourceType.CUSTOM
        },
        sourceId = itemId.ifBlank { null },
        nameSnapshot = nameSnapshot,
        weightGrams = weightGrams,
        nutrition = nutrition,
        cost = estimatedCost,
        idempotencyKey = IdempotencyKey.generate(),
        syncStatus = SyncStatus.PENDING,
    )
}
