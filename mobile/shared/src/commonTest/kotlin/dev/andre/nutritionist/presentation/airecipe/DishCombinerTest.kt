package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RecipeIngredient
import kotlin.test.Test
import kotlin.test.assertEquals

class DishCombinerTest {

    private fun dish(title: String, grams: Double, kcalPer100: Double, cost: Long, ingredientCost: Long?) = Recipe(
        id = RecipeId(title),
        title = title,
        nutrition = NutritionFacts(kcalPer100, 10.0, 5.0, 20.0),
        estimatedCost = Money.fromMinor(cost),
        ingredients = listOf(
            RecipeIngredient(name = title, weightGrams = grams, nutritionPer100g = NutritionFacts(kcalPer100, 10.0, 5.0, 20.0), cost = ingredientCost?.let(Money::fromMinor)),
        ),
    )

    @Test
    fun `several dishes become one card with summed weight and cost`() {
        val soup = dish("Суп", 300.0, 50.0, 4_000, 4_000)
        val salad = dish("Салат", 100.0, 100.0, 2_000, 2_000)

        val combined = DishCombiner.combine(listOf(soup, salad))

        assertEquals("Суп + Салат", combined.title)
        assertEquals(400.0, combined.totalWeightGrams)
        assertEquals(6_000L, combined.estimatedCost.amountMinor)
        assertEquals(62.5, combined.nutrition.calories, 0.01)
    }

    @Test
    fun `a dish without its own price takes the sum of its ingredients so the diary never shows zero`() {
        val priced = DishCombiner.withCost(dish("Каша", 200.0, 120.0, 0, 3_500))

        assertEquals(3_500L, priced.estimatedCost.amountMinor)
        assertEquals(0L, DishCombiner.withCost(dish("Вода", 200.0, 0.0, 0, null)).estimatedCost.amountMinor)
    }
}
