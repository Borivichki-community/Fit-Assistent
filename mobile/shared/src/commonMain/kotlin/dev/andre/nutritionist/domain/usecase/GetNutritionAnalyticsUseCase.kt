package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.calculator.NutritionAnalyticsCalculator
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.coroutines.DefaultCoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.PeriodAnalytics
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/**
 * UseCase расчёта аналитики КБЖУ и трат бюджета за произвольный период (включая режим тренера через targetUserId).
 */
class GetNutritionAnalyticsUseCase(
    private val diaryRepository: DiaryRepository,
    private val profileRepository: ProfileRepository,
    private val dispatchers: CoroutineDispatchers = DefaultCoroutineDispatchers(),
    private val currentUserIdProvider: () -> UserId? = { null },
) {

    suspend operator fun invoke(
        fromDate: LocalDate,
        toDate: LocalDate,
        targetUserId: UserId? = null,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Result<PeriodAnalytics> = withContext(dispatchers.io) {
        if (fromDate > toDate) {
            return@withContext Result.failure(
                DomainError.ValidationError(
                    field = "dateRange",
                    reason = "fromDate ($fromDate) must be on or before toDate ($toDate)",
                ),
            )
        }

        try {
            val records = diaryRepository.getRange(
                fromIso = fromDate.toString(),
                untilIso = toDate.toString(),
                targetUserId = targetUserId,
                timeZone = timeZone.id,
            ).getOrThrow()

            val effectiveUserId = targetUserId ?: currentUserIdProvider()
            val profile = effectiveUserId?.let { profileRepository.getProfile(it) }

            Result.success(
                NutritionAnalyticsCalculator.calculate(
                    records = records,
                    profile = profile,
                    fromDate = fromDate,
                    toDate = toDate,
                    timeZone = timeZone,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
