package dev.andre.nutritionist.recipe.domain.validator

import com.budgetntr.proto.recipe.v1.MealType
import dev.andre.nutritionist.recipe.domain.model.CatalogProduct
import dev.andre.nutritionist.recipe.domain.model.GeneratedMeal
import dev.andre.nutritionist.recipe.domain.model.MealPlanRequest
import dev.andre.nutritionist.recipe.domain.model.TargetNutrition
import dev.andre.nutritionist.recipe.domain.model.TargetPeriod
import dev.andre.nutritionist.recipe.infrastructure.llm.InvalidMenu
import kotlin.math.roundToInt

/**
 * Подгоняет граммовки ответа модели: калории — под остаток приёма пищи или дня, стоимость — под бюджет.
 * Блюда лишних приёмов пищи отбрасываются.
 */
class PortionFitter(
    private val request: MealPlanRequest,
    products: List<CatalogProduct>,
) {
    private val prices = products.associate { it.id.raw to it.pricePer100gMinor }

    fun fit(meals: List<GeneratedMeal>): List<GeneratedMeal> {
        val fitted = if (request.mealTargets.isEmpty()) toTotal(meals) else toTargets(meals)
        return toBudget(fitted)
    }

    /** Приём пищи может состоять из нескольких блюд: калории слота делятся между ними пропорционально. */
    private fun toTargets(meals: List<GeneratedMeal>): List<GeneratedMeal> =
        request.mealTargets.flatMap { target ->
            val ofSlot = meals.filter { it.type == protoType(target.meal) }
            if (ofSlot.isEmpty()) throw InvalidMenu("Meal plan misses a requested meal")
            val factor = factor(target.calories, ofSlot.sumOf { it.nutrition.calories }, MEAL_FACTORS)
            ofSlot.map { scaled(it, factor) }
        }

    private fun toTotal(meals: List<GeneratedMeal>): List<GeneratedMeal> {
        val factor = factor(request.targetNutrition.calories, meals.sumOf { it.nutrition.calories }, TOTAL_FACTORS)
        return meals.map { scaled(it, factor) }
    }

    private fun toBudget(meals: List<GeneratedMeal>): List<GeneratedMeal> {
        val cost = meals.sumOf { it.estimatedCostMinor }
        if (cost <= request.maxBudgetMinor) return meals
        val factor = request.maxBudgetMinor.toDouble() / cost
        val cheaper = meals.map { scaled(it, factor * ROUNDING_MARGIN) }
        val asked = meals.sumOf { it.nutrition.calories }
        if (cheaper.sumOf { it.nutrition.calories } < asked * MIN_AFFORDABLE) {
            throw InvalidMenu("Meal plan does not fit the budget")
        }
        return cheaper
    }

    private fun factor(
        target: Double,
        actual: Double,
        range: ClosedFloatingPointRange<Double>,
    ): Double = if (actual > 0) (target / actual).coerceIn(range) else 1.0

    private fun scaled(
        meal: GeneratedMeal,
        factor: Double,
    ): GeneratedMeal {
        if (factor in UNCHANGED) return meal
        val ingredients = meal.ingredients.map { it.copy(grams = (it.grams * factor).roundToInt().coerceAtLeast(1)) }

        fun sum(value: (TargetNutrition) -> Double): Double =
            ingredients.sumOf { item -> (item.per100g?.let(value) ?: 0.0) * item.grams / 100.0 }

        return meal.copy(
            ingredients = ingredients,
            nutrition = TargetNutrition(sum { it.calories }, sum { it.proteinsGrams }, sum { it.fatsGrams }, sum { it.carbsGrams }),
            estimatedCostMinor = ingredients.sumOf { ((prices[it.productId] ?: DEFAULT_PRICE) * it.grams + 50) / 100 },
        )
    }

    private fun protoType(meal: TargetPeriod): MealType =
        when (meal) {
            TargetPeriod.BREAKFAST -> MealType.MEAL_TYPE_BREAKFAST
            TargetPeriod.LUNCH -> MealType.MEAL_TYPE_LUNCH
            TargetPeriod.DINNER -> MealType.MEAL_TYPE_DINNER
            TargetPeriod.SNACK -> MealType.MEAL_TYPE_SNACK
            TargetPeriod.DAY, TargetPeriod.UNSPECIFIED -> MealType.MEAL_TYPE_UNSPECIFIED
        }

    private companion object {
        const val DEFAULT_PRICE = 100L
        const val ROUNDING_MARGIN = 0.99

        /** Дешевле, чем половина калорий, меню уже не то, что просили. */
        const val MIN_AFFORDABLE = 0.5
        val MEAL_FACTORS = 0.5..2.0
        val TOTAL_FACTORS = 0.6..1.5
        val UNCHANGED = 0.97..1.03
    }
}
