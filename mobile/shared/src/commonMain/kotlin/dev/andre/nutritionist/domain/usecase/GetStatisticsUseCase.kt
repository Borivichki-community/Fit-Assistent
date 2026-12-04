package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.calculator.NutritionAnalyticsCalculator
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionStatistics
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.StatisticsPeriod
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * Статистика питания и расходов за неделю, месяц или всё время ведения дневника
 * со сравнением расходов с предыдущим периодом.
 */
class GetStatisticsUseCase(
    private val diaryRepository: DiaryRepository,
    private val profileRepository: ProfileRepository,
    private val dispatchers: CoroutineDispatchers,
    private val clock: Clock = Clock.System,
    private val timeZoneProvider: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {

    /**
     * @param anchor любой день нужного периода; null означает текущий период.
     * @param savedOnly посчитать по записям, уже лежащим на устройстве, не обращаясь к серверу.
     */
    suspend operator fun invoke(
        userId: UserId,
        period: StatisticsPeriod,
        anchor: LocalDate? = null,
        savedOnly: Boolean = false,
    ): Result<NutritionStatistics> = withContext(dispatchers.io) {
        try {
            val timeZone = timeZoneProvider()
            val today = clock.now().toLocalDateTime(timeZone).date
            val profile = loadProfile(userId)
            Result.success(
                when (period) {
                    StatisticsPeriod.WEEK -> {
                        val monday = (anchor ?: today).minus((anchor ?: today).dayOfWeek.ordinal, DateTimeUnit.DAY)
                        bounded(
                            period = period,
                            from = monday,
                            to = monday.plus(DAYS_IN_WEEK - 1, DateTimeUnit.DAY),
                            previousFrom = monday.minus(DAYS_IN_WEEK, DateTimeUnit.DAY),
                            today = today,
                            profile = profile,
                            timeZone = timeZone,
                            savedOnly = savedOnly,
                        )
                    }

                    StatisticsPeriod.MONTH -> {
                        val day = anchor ?: today
                        val first = LocalDate(day.year, day.month, 1)
                        bounded(
                            period = period,
                            from = first,
                            to = first.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY),
                            previousFrom = first.minus(1, DateTimeUnit.MONTH),
                            today = today,
                            profile = profile,
                            timeZone = timeZone,
                            savedOnly = savedOnly,
                        )
                    }

                    StatisticsPeriod.ALL_TIME -> allTime(today, profile, timeZone, savedOnly)
                },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private suspend fun bounded(
        period: StatisticsPeriod,
        from: LocalDate,
        to: LocalDate,
        previousFrom: LocalDate,
        today: LocalDate,
        profile: Profile?,
        timeZone: TimeZone,
        savedOnly: Boolean,
    ): NutritionStatistics {
        // Одним запросом читаются и предыдущий период, и выбранный.
        val records = loadRecords(previousFrom, to, timeZone, savedOnly)
        val elapsedTo = minOf(maxOf(today, from), to)
        val whole = NutritionAnalyticsCalculator.calculate(records, profile, from, to, timeZone)
        val summary = NutritionAnalyticsCalculator.calculate(records, profile, from, elapsedTo, timeZone)

        // Незаконченный период сравнивается с таким же числом дней предыдущего.
        val previousEnd = from.minus(1, DateTimeUnit.DAY)
        val previousTo = if (elapsedTo == to) {
            previousEnd
        } else {
            minOf(previousFrom.plus(from.daysUntil(elapsedTo), DateTimeUnit.DAY), previousEnd)
        }
        val previous = NutritionAnalyticsCalculator.calculate(records, profile, previousFrom, previousTo, timeZone)

        return NutritionStatistics(
            period = period,
            today = today,
            summary = summary,
            days = whole.dailyBreakdown,
            budgetLimit = whole.budgetLimit,
            dailyBudget = NutritionAnalyticsCalculator.budgetFor(profile, 1),
            previousSpent = previous.totalSpent.takeIf { it > Money.ZERO },
        )
    }

    private suspend fun allTime(
        today: LocalDate,
        profile: Profile?,
        timeZone: TimeZone,
        savedOnly: Boolean,
    ): NutritionStatistics {
        val records = loadRecords(ALL_TIME_START, today, timeZone, savedOnly)
        val firstDay = records.minOfOrNull { it.recordedAt.toLocalDateTime(timeZone).date }
        val from = firstDay?.coerceIn(ALL_TIME_START, today) ?: today
        val summary = NutritionAnalyticsCalculator.calculate(records, profile, from, today, timeZone)
        return NutritionStatistics(
            period = StatisticsPeriod.ALL_TIME,
            today = today,
            summary = summary,
            days = summary.dailyBreakdown,
            budgetLimit = summary.budgetLimit,
            dailyBudget = NutritionAnalyticsCalculator.budgetFor(profile, 1),
            previousSpent = null,
        )
    }

    private suspend fun loadRecords(
        from: LocalDate,
        to: LocalDate,
        timeZone: TimeZone,
        savedOnly: Boolean,
    ): List<MealRecord> =
        if (savedOnly) {
            diaryRepository.getDailyRecords(
                fromEpochMs = from.atStartOfDayIn(timeZone).toEpochMilliseconds(),
                toEpochMs = to.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone).toEpochMilliseconds() - 1,
            ).getOrThrow()
        } else {
            diaryRepository.getRange(
                fromIso = from.toString(),
                untilIso = to.toString(),
                timeZone = timeZone.id,
            ).getOrThrow()
        }

    /** Без профиля статистика остаётся доступной, но без норм и бюджета. */
    private suspend fun loadProfile(userId: UserId): Profile? =
        try {
            profileRepository.getProfile(userId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    private companion object {
        const val DAYS_IN_WEEK = 7
        val ALL_TIME_START = LocalDate(2020, 1, 1)
    }
}
