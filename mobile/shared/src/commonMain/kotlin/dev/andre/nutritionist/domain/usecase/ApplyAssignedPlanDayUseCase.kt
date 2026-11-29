package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.repository.CoachPlanRepository
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Clock

/**
 * Переносит в дневник блюда принятого рациона, приходящиеся на дату. Работает без сети: рацион берётся с устройства,
 * а записи дневника уйдут на сервер при синхронизации.
 */
class ApplyAssignedPlanDayUseCase(
    private val applyDay: ApplyMealPlanDayToDiaryUseCase,
    private val coachPlans: CoachPlanRepository,
    private val clock: Clock = Clock.System,
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    suspend operator fun invoke(
        assignment: PlanAssignment,
        date: LocalDate,
    ): Result<List<MealRecord>> {
        if (!assignment.isUsable(clock.now())) {
            return refuse("assignment", "Plan is not accepted or its access has ended")
        }
        val dayNumber = assignment.dayNumberOn(date) ?: return refuse("date", "The plan does not cover this date")
        if (dayNumber in assignment.appliedDays) return refuse("date", "This day is already in the diary")
        // Полдень выбранной даты: запись остаётся в этом дне при любом небольшом смещении часового пояса.
        val recordedAt = LocalDateTime(date.year, date.month, date.day, NOON_HOUR, 0).toInstant(timeZone())
        return applyDay(plan = assignment.plan, dayNumber = dayNumber, recordedAt = recordedAt)
            .onSuccess { coachPlans.markDayApplied(assignment.id, dayNumber) }
    }

    private fun refuse(
        field: String,
        reason: String,
    ): Result<List<MealRecord>> = Result.failure(DomainError.ValidationError(field = field, reason = reason))

    private companion object {
        const val NOON_HOUR = 12
    }
}
