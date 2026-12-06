package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.domain.model.CatalogProduct
import dev.andre.nutritionist.recipe.domain.model.MealPlanRequest
import dev.andre.nutritionist.recipe.domain.model.MenuIngredient
import dev.andre.nutritionist.recipe.domain.model.ProductId
import dev.andre.nutritionist.recipe.domain.model.TargetNutrition
import dev.andre.nutritionist.recipe.domain.model.TargetPeriod
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FallbackPlannerTest {
    private val products =
        listOf(
            CatalogProduct(ProductId("fish"), "Треска отварная", 80.0, 18.0, 1.0, 0.0, 600),
            CatalogProduct(ProductId("oat"), "Овсяная каша на воде", 71.0, 2.5, 1.5, 12.0, 100),
            CatalogProduct(ProductId("chicken"), "Куриная грудка", 150.0, 29.0, 3.0, 0.0, 400),
        )

    private fun dish(
        title: String,
        ingredient: String,
    ) = ReadyDish(title, "Приготовьте.", listOf(MenuIngredient(ingredient, ingredient, 200, TargetNutrition(100.0, 5.0, 2.0, 15.0))))

    private fun titles(
        note: String,
        dishes: List<ReadyDish> = emptyList(),
        shown: List<String> = emptyList(),
        period: TargetPeriod = TargetPeriod.BREAKFAST,
    ) = FallbackPlanner(
        MealPlanRequest(period, TargetNutrition(400.0, 20.0, 10.0, 40.0), 100_000, userNote = note, excludedTitles = shown),
        products,
        mapOf("Овсяная каша" to 100L),
        dishes,
    ).plan()
        .meals
        .map { it.title }

    @Test
    fun `the named product is offered even with little protein`() {
        assertEquals(listOf("Сбалансированное блюдо: Овсяная каша на воде"), titles("овсянка"))
    }

    @Test
    fun `a ready dish with the named product comes before the product itself`() {
        val dishes = listOf(dish("Омлет", "Яйцо"), dish("Овсяная каша с яблоком", "Овсяная каша"))

        val plan = titles("хочу овсянку", dishes)

        assertEquals(listOf("Овсяная каша с яблоком"), plan)
        assertEquals(listOf("Сбалансированное блюдо: Овсяная каша на воде"), titles("овсянка", dishes, shown = plan))
    }

    @Test
    fun `without wishes a ready dish fits the meal and grams match the calories`() {
        val dishes = listOf(dish("Суп с овощами", "Овощи"), dish("Гречневая каша", "Гречка"))
        val plan =
            FallbackPlanner(
                MealPlanRequest(TargetPeriod.BREAKFAST, TargetNutrition(400.0, 20.0, 10.0, 40.0), 100_000),
                products,
                emptyMap(),
                dishes,
            ).plan()

        assertEquals("Гречневая каша", plan.meals.single().title)
        assertEquals(
            400.0,
            plan.meals
                .single()
                .nutrition.calories,
            1.0,
        )
    }

    @Test
    fun `forbidden food is never offered`() {
        val dishes = listOf(dish("Рыбная каша", "Треска"))

        assertEquals(listOf("Сбалансированное блюдо: Куриная грудка"), titles("не люблю рыбу", dishes))
    }
}
