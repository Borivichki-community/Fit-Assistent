package dev.andre.nutritionist.domain.calculator

import dev.andre.nutritionist.domain.model.DailyNutritionPoint
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.PeriodAnalytics
import dev.andre.nutritionist.domain.model.Profile
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Чистый расчёт аналитики дневника за период. Средние значения считаются только по дням с записями,
 * бюджет периода равен дневной доле недельного бюджета, умноженной на число дней.
 */
object NutritionAnalyticsCalculator {

    private const val GOAL_TOLERANCE_RATIO = 0.10
    private const val DAYS_IN_WEEK = 7

    fun calculate(
        records: List<MealRecord>,
        profile: Profile?,
        fromDate: LocalDate,
        toDate: LocalDate,
        timeZone: TimeZone,
    ): PeriodAnalytics {
        require(fromDate <= toDate) { "fromDate ($fromDate) must be on or before toDate ($toDate)" }

        val targetCaloriesPerDay = profile?.nutritionGoal?.targetCalories ?: 0
        val daysCount = fromDate.daysUntil(toDate) + 1
        val recordsByDate = records
            .groupBy { it.recordedAt.toLocalDateTime(timeZone).date }
            .filterKeys { it in fromDate..toDate }
        val periodRecords = recordsByDate.values.flatten()

        val dailyBreakdown = buildList(daysCount) {
            var current = fromDate // mutable by design: обход дней периода
            while (current <= toDate) {
                add(dayPoint(current, recordsByDate[current].orEmpty(), targetCaloriesPerDay))
                current = current.plus(1, DateTimeUnit.DAY)
            }
        }

        val activeDaysCount = recordsByDate.size
        val totalCalories = dailyBreakdown.sumOf { it.calories }
        val averageCalories = if (activeDaysCount > 0) {
            (totalCalories.toDouble() / activeDaysCount).roundToInt()
        } else {
            0
        }
        val totalSpent = Money.fromMinor(dailyBreakdown.sumOf { it.spent.amountMinor })
        val budgetLimit = budgetFor(profile, daysCount)
        val budgetUsagePercent = if (budgetLimit.amountMinor > 0L) {
            ((totalSpent.amountMinor.toDouble() / budgetLimit.amountMinor.toDouble()) * 100.0).roundToInt()
        } else {
            0
        }
        val calorieAdherencePercent = if (activeDaysCount > 0 && targetCaloriesPerDay > 0) {
            val deviationRatio = abs(averageCalories - targetCaloriesPerDay) / targetCaloriesPerDay.toDouble()
            ((1.0 - deviationRatio) * 100.0).coerceIn(0.0, 100.0).roundToInt()
        } else {
            0
        }

        return PeriodAnalytics(
            fromDate = fromDate,
            toDate = toDate,
            daysCount = daysCount,
            activeDaysCount = activeDaysCount,
            totalCalories = totalCalories,
            averageCalories = averageCalories,
            averageProteinsGrams = average(periodRecords.sumOf { it.nutrition.proteins }, activeDaysCount),
            averageFatsGrams = average(periodRecords.sumOf { it.nutrition.fats }, activeDaysCount),
            averageCarbsGrams = average(periodRecords.sumOf { it.nutrition.carbs }, activeDaysCount),
            targetCaloriesPerDay = targetCaloriesPerDay,
            targetProteinsPerDay = profile?.nutritionGoal?.targetProteinsGrams ?: 0.0,
            targetFatsPerDay = profile?.nutritionGoal?.targetFatsGrams ?: 0.0,
            targetCarbsPerDay = profile?.nutritionGoal?.targetCarbsGrams ?: 0.0,
            totalSpent = totalSpent,
            budgetLimit = budgetLimit,
            budgetUsagePercent = budgetUsagePercent,
            isBudgetExceeded = budgetLimit.amountMinor > 0L && totalSpent > budgetLimit,
            calorieAdherencePercent = calorieAdherencePercent,
            dailyBreakdown = dailyBreakdown,
            spentByMealType = spentByMealType(periodRecords),
            unpricedEntriesCount = periodRecords.count { (it.cost?.amountMinor ?: 0L) <= 0L },
        )
    }

    /** Бюджет на указанное число дней; ноль, если недельный бюджет не задан. */
    fun budgetFor(profile: Profile?, daysCount: Int): Money {
        val weeklyBudget = profile?.weeklyBudget ?: 0.0
        return if (weeklyBudget > 0.0) {
            Money.fromRubles(weeklyBudget * daysCount / DAYS_IN_WEEK)
        } else {
            Money.ZERO
        }
    }

    private fun dayPoint(date: LocalDate, records: List<MealRecord>, targetCalories: Int): DailyNutritionPoint {
        val calories = records.sumOf { it.nutrition.calories }.roundToInt()
        return DailyNutritionPoint(
            date = date,
            calories = calories,
            proteinsGrams = roundOneDecimal(records.sumOf { it.nutrition.proteins }),
            fatsGrams = roundOneDecimal(records.sumOf { it.nutrition.fats }),
            carbsGrams = roundOneDecimal(records.sumOf { it.nutrition.carbs }),
            spent = Money.fromMinor(records.sumOf { it.cost?.amountMinor ?: 0L }),
            isCalorieGoalMet = records.isNotEmpty() && targetCalories > 0 &&
                abs(calories - targetCalories) <= targetCalories * GOAL_TOLERANCE_RATIO,
            entriesCount = records.size,
        )
    }

    private fun spentByMealType(records: List<MealRecord>): Map<MealType, Money> =
        records.groupBy { it.mealType }
            .mapValues { (_, items) -> Money.fromMinor(items.sumOf { it.cost?.amountMinor ?: 0L }) }

    private fun average(total: Double, days: Int): Double =
        if (days > 0) roundOneDecimal(total / days) else 0.0

    private fun roundOneDecimal(value: Double): Double =
        (value * 10.0).roundToInt() / 10.0
}
