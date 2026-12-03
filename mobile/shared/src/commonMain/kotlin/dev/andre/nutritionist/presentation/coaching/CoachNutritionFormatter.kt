package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.calculator.NutritionCalculator
import dev.andre.nutritionist.domain.model.ClientTargets
import dev.andre.nutritionist.domain.model.GoalType
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.presentation.formatters.MoneyFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter
import kotlin.math.roundToInt

/** «План против факта»: строки для карточек тренера. */
internal object CoachNutritionFormatter {

    fun goal(goalType: GoalType): String? = when (goalType) {
        GoalType.LOSE_WEIGHT -> "Цель: похудение"
        GoalType.MAINTAIN -> "Цель: поддержание"
        GoalType.GAIN_WEIGHT -> "Цель: набор массы"
        GoalType.UNKNOWN -> null
    }

    fun day(meals: List<MealRecord>, targets: ClientTargets?): CoachClientDayUi {
        val totals = NutritionCalculator.sumNutrition(meals.map { it.nutrition })
        val calorieTarget = targets?.calories?.takeIf { it > 0 }
        val percent = calorieTarget?.let { (totals.calories * 100.0 / it).roundToInt() }
        val isDeficit = percent != null && meals.isNotEmpty() && percent < DEFICIT_BELOW
        val isSurplus = percent != null && percent > SURPLUS_ABOVE
        return CoachClientDayUi(
            headline = when {
                percent == null -> "Норма не задана"
                isDeficit -> "Дефицит −${100 - percent}%"
                isSurplus -> "Превышение +${percent - 100}%"
                else -> "$percent% нормы"
            },
            isWarning = isDeficit || isSurplus,
            metrics = listOf(
                MacroMetricUi(
                    label = "Калории",
                    value = NutritionFormatter.formatCaloriesNumber(totals.calories),
                    target = calorieTarget?.let { "/ ${NutritionFormatter.formatCaloriesNumber(it.toDouble())}" },
                    isHighlighted = true,
                ),
                macro("Белки", totals.proteins, targets?.proteinsGrams),
                macro("Жиры", totals.fats, targets?.fatsGrams),
                macro("Углеводы", totals.carbs, targets?.carbsGrams),
            ),
            progress = calorieTarget?.let { (totals.calories / it).toFloat().coerceIn(0f, 1f) },
            diaryLabel = if (meals.isEmpty()) "Сегодня не заполнялся" else "Дневник заполнен · записей: ${meals.size}",
            hasEntries = meals.isNotEmpty(),
            spendLabel = spend(meals, targets),
        )
    }

    /** Расход дня против дневной доли недельного бюджета. */
    fun spend(meals: List<MealRecord>, targets: ClientTargets?): String {
        val priced = meals.mapNotNull { it.cost }
        val spent = priced.fold(Money.fromMinor(0L)) { sum, cost -> sum + cost }
        val daily = targets?.weeklyBudget?.amountMinor?.takeIf { it > 0 }?.let { Money.fromMinor(it / DAYS_IN_WEEK) }
        val limit = daily?.let { " из ${MoneyFormatter.format(it)}" }.orEmpty()
        // Записи без цены не выдаются за бесплатные.
        val incomplete = if (priced.size < meals.size) " (не все цены)" else ""
        return "Расход: ${MoneyFormatter.format(spent)}$limit$incomplete"
    }

    private fun macro(label: String, fact: Double, target: Double?) = MacroMetricUi(
        label = label,
        value = NutritionFormatter.formatMacroValue(fact),
        target = target?.takeIf { it > 0.0 }?.let { "/ ${NutritionFormatter.formatMacroValue(it)} г" },
    )

    private const val DEFICIT_BELOW = 60
    private const val SURPLUS_ABOVE = 115
    private const val DAYS_IN_WEEK = 7
}
