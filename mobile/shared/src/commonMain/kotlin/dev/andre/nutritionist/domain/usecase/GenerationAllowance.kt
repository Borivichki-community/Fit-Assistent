package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.calorieShare

/** То, что уже лежит в дне: запись дневника или позиция плана. */
data class EatenFood(
    val mealType: MealType,
    val nutrition: NutritionFacts,
    val cost: Money? = null,
)

/** Сколько калорий и БЖУ остаётся приёму пищи. */
data class MealAllowance(
    val mealType: MealType,
    val nutrition: NutritionFacts,
)

/**
 * Остаток, в который должна уложиться генерация. [budget] — null, когда бюджет в профиле не задан;
 * [meals] — приёмы пищи, для которых ещё нужны блюда.
 */
data class GenerationAllowance(
    val nutrition: NutritionFacts,
    val budget: Money?,
    val meals: List<MealAllowance> = emptyList(),
)

/** Считает остаток дня и приёма пищи по норме, дневному бюджету и тому, что уже добавлено. */
object GenerationAllowanceCalculator {
    /** Приёму пищи достаётся четверть дневного бюджета. */
    private const val BUDGET_PARTS = 4

    /** Приём пищи набран, когда от его нормы калорий осталось меньше пятой части. */
    private const val FILLED_REMAINDER = 0.2

    /** Открытые приёмы пищи добирают пропущенное в остальных, но не больше чем на четверть. */
    private const val MAX_STRETCH = 1.25

    fun forMeal(
        goal: NutritionFacts,
        dailyBudget: Money?,
        eaten: List<EatenFood>,
        mealType: MealType,
    ): GenerationAllowance {
        val inMeal = eaten.filter { it.mealType == mealType }
        val nutrition = lower(
            rest(goal * mealType.calorieShare(), inMeal),
            rest(goal, eaten),
        )
        val budget = dailyBudget?.let { daily ->
            val mealRest = daily.amountMinor / BUDGET_PARTS - spent(inMeal)
            val dayRest = daily.amountMinor - spent(eaten)
            Money.fromMinor(minOf(mealRest, dayRest).coerceAtLeast(0L))
        }
        return GenerationAllowance(nutrition, budget, listOf(MealAllowance(mealType, nutrition)))
    }

    fun forDay(
        goal: NutritionFacts,
        dailyBudget: Money?,
        eaten: List<EatenFood>,
    ): GenerationAllowance {
        val dayRest = rest(goal, eaten)
        val open = MealType.entries.mapNotNull { mealType ->
            val norm = goal * mealType.calorieShare()
            val left = rest(norm, eaten.filter { it.mealType == mealType })
            MealAllowance(mealType, left).takeIf { left.calories >= norm.calories * FILLED_REMAINDER && left.calories > 0 }
        }
        val asked = open.sumOf { it.nutrition.calories }
        val factor = if (asked > 0) (dayRest.calories / asked).coerceAtMost(MAX_STRETCH) else 0.0
        val meals = if (factor > 0) open.map { it.copy(nutrition = it.nutrition * factor) } else emptyList()
        val budget = dailyBudget?.let { Money.fromMinor((it.amountMinor - spent(eaten)).coerceAtLeast(0L)) }
        val total = meals.fold(NutritionFacts.ZERO) { sum, meal -> sum + meal.nutrition }
        return GenerationAllowance(lower(total, dayRest), budget, meals)
    }

    private fun rest(norm: NutritionFacts, eaten: List<EatenFood>): NutritionFacts {
        val used = eaten.fold(NutritionFacts.ZERO) { sum, food -> sum + food.nutrition }
        return NutritionFacts(
            calories = (norm.calories - used.calories).coerceAtLeast(0.0),
            proteins = (norm.proteins - used.proteins).coerceAtLeast(0.0),
            fats = (norm.fats - used.fats).coerceAtLeast(0.0),
            carbs = (norm.carbs - used.carbs).coerceAtLeast(0.0),
        )
    }

    private fun lower(first: NutritionFacts, second: NutritionFacts): NutritionFacts = NutritionFacts(
        calories = minOf(first.calories, second.calories),
        proteins = minOf(first.proteins, second.proteins),
        fats = minOf(first.fats, second.fats),
        carbs = minOf(first.carbs, second.carbs),
    )

    private fun spent(eaten: List<EatenFood>): Long = eaten.sumOf { it.cost?.amountMinor ?: 0L }
}
