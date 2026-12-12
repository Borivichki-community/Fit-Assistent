package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.calculator.NutritionAnalyticsCalculator
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.DiaryReport
import dev.andre.nutritionist.domain.model.DiaryReportDay
import dev.andre.nutritionist.domain.model.FrequentDish
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.ReportPeriod
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** Собирает отчёт о питании за последние дни: записи по дням, итоги, расходы и частые блюда. */
class BuildDiaryReportUseCase(
    private val diaryRepository: DiaryRepository,
    private val profileRepository: ProfileRepository,
    private val dispatchers: CoroutineDispatchers,
    private val exercises: dev.andre.nutritionist.domain.repository.ExerciseRepository? = null,
    private val progress: dev.andre.nutritionist.domain.repository.ProgressRepository? = null,
    private val clock: Clock = Clock.System,
    private val timeZoneProvider: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    /** Успех с null — за выбранный срок записей нет, отчёт составлять не из чего. */
    suspend operator fun invoke(userId: UserId, period: ReportPeriod): Result<DiaryReport?> =
        withContext(dispatchers.io) {
            runCatching { build(userId, period) }
                .onFailure { if (it is CancellationException) throw it }
        }

    private suspend fun build(userId: UserId, period: ReportPeriod): DiaryReport? {
        val timeZone = timeZoneProvider()
        val today = clock.now().toLocalDateTime(timeZone).date
        val earliest = period.days?.let { today.minus(it - 1, DateTimeUnit.DAY) } ?: ALL_TIME_START
        val records = diaryRepository.getRange(
            fromIso = earliest.toString(),
            untilIso = today.toString(),
            timeZone = timeZone.id,
        ).getOrThrow()
        val byDate = records
            .groupBy { it.recordedAt.toLocalDateTime(timeZone).date }
            .filterKeys { it in earliest..today }
        val workouts = exercises?.observeRange(earliest, today)?.first().orEmpty().sortedBy { it.day }
        val measurements = progress?.observe(userId)?.first().orEmpty()
            .filter { it.day in earliest..today && !it.isEmpty }
            .sortedBy { it.day }
        // Отчёт есть, если за срок записано хоть что-то: еда, упражнения или замеры.
        val firstDay = listOfNotNull(byDate.keys.minOrNull(), workouts.firstOrNull()?.day, measurements.firstOrNull()?.day)
            .minOrNull() ?: return null
        // За всё время отсчёт идёт с первой записи, иначе пустые годы исказят бюджет.
        val from = if (period.days == null) firstDay else earliest
        val analytics = NutritionAnalyticsCalculator.calculate(records, loadProfile(userId), from, today, timeZone)
        return DiaryReport(
            createdOn = today,
            analytics = analytics,
            days = analytics.dailyBreakdown.mapNotNull { point ->
                byDate[point.date]?.let { day ->
                    DiaryReportDay(point, day.sortedWith(compareBy({ it.mealType.ordinal }, { it.recordedAt })))
                }
            },
            frequentDishes = frequentDishes(byDate.values.flatten()),
            exercises = workouts,
            progress = measurements,
        )
    }

    private fun frequentDishes(records: List<MealRecord>): List<FrequentDish> =
        records.groupBy { it.nameSnapshot.trim() }
            .map { (name, same) ->
                FrequentDish(name, same.size, Money.fromMinor(same.sumOf { it.cost?.amountMinor ?: 0L }))
            }
            .sortedWith(compareByDescending<FrequentDish> { it.times }.thenBy { it.name })
            .take(FREQUENT_LIMIT)

    /** Без профиля отчёт составляется, но без норм и бюджета. */
    private suspend fun loadProfile(userId: UserId): Profile? =
        try {
            profileRepository.observeProfile(userId).first()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

    private companion object {
        const val FREQUENT_LIMIT = 10
        val ALL_TIME_START = LocalDate(2020, 1, 1)
    }
}
