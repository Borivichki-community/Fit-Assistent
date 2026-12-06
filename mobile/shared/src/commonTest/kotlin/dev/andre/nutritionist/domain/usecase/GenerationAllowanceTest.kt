package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import kotlin.test.Test
import kotlin.test.assertEquals

class GenerationAllowanceTest {
    private val goal = NutritionFacts(calories = 2000.0, proteins = 100.0, fats = 80.0, carbs = 200.0)
    private val budget = Money.fromRubles(400.0)

    private fun food(mealType: MealType, calories: Double, rubles: Double) =
        EatenFood(mealType, NutritionFacts(calories = calories), Money.fromRubles(rubles))

    @Test
    fun `an empty meal gets its share of the day and a quarter of the budget`() {
        val allowance = GenerationAllowanceCalculator.forMeal(goal, budget, emptyList(), MealType.BREAKFAST)

        assertEquals(500.0, allowance.nutrition.calories)
        assertEquals(Money.fromRubles(100.0), allowance.budget)
    }

    @Test
    fun `food already in the meal reduces its calories and budget`() {
        val allowance = GenerationAllowanceCalculator.forMeal(
            goal, budget, listOf(food(MealType.BREAKFAST, 200.0, 60.0)), MealType.BREAKFAST,
        )

        assertEquals(300.0, allowance.nutrition.calories)
        assertEquals(Money.fromRubles(40.0), allowance.budget)
    }

    @Test
    fun `a meal never takes more than the day has left`() {
        val eaten = listOf(food(MealType.LUNCH, 1800.0, 350.0))

        val allowance = GenerationAllowanceCalculator.forMeal(goal, budget, eaten, MealType.DINNER)

        assertEquals(200.0, allowance.nutrition.calories)
        assertEquals(Money.fromRubles(50.0), allowance.budget)
    }

    @Test
    fun `a day skips the filled meal and fits the rest into what is left`() {
        val eaten = listOf(food(MealType.BREAKFAST, 520.0, 120.0))

        val allowance = GenerationAllowanceCalculator.forDay(goal, budget, eaten)

        assertEquals(listOf(MealType.LUNCH, MealType.DINNER, MealType.SNACK), allowance.meals.map { it.mealType })
        assertEquals(1480.0, allowance.nutrition.calories, 0.01)
        assertEquals(1480.0, allowance.meals.sumOf { it.nutrition.calories }, 0.01)
        assertEquals(Money.fromRubles(280.0), allowance.budget)
    }

    @Test
    fun `an eaten day asks for nothing`() {
        val allowance = GenerationAllowanceCalculator.forDay(goal, null, listOf(food(MealType.DINNER, 2100.0, 0.0)))

        assertEquals(emptyList(), allowance.meals)
        assertEquals(null, allowance.budget)
    }
}
