package dev.andre.nutritionist.recipe.domain.service

import com.budgetntr.proto.recipe.v1.MealType
import dev.andre.nutritionist.recipe.config.RecipeProperties
import dev.andre.nutritionist.recipe.domain.model.CatalogProduct
import dev.andre.nutritionist.recipe.domain.model.MealPlanRequest
import dev.andre.nutritionist.recipe.domain.model.MealTarget
import dev.andre.nutritionist.recipe.domain.model.ProductId
import dev.andre.nutritionist.recipe.domain.model.TargetNutrition
import dev.andre.nutritionist.recipe.domain.model.TargetPeriod
import dev.andre.nutritionist.recipe.domain.validator.MenuValidator
import dev.andre.nutritionist.recipe.infrastructure.llm.InvalidMenu
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper

class PortionFitterTest {
    private val validator = MenuValidator(JsonMapper.builder().build(), RecipeProperties())
    private val rice = CatalogProduct(ProductId("rice"), "Рис", 200.0, 4.0, 1.0, 40.0, 1_000)

    private fun meal(
        type: String,
        grams: Int,
    ) = """{"type":"$type","title":"Рис","products":[{"id":"rice","grams":$grams}]}"""

    private fun plan(
        request: MealPlanRequest,
        vararg meals: String,
    ) = validator.validateMealPlan("""{"meals":[${meals.joinToString(",")}]}""", request, listOf(rice))

    private fun day(
        calories: Double,
        budgetMinor: Long,
        vararg targets: MealTarget,
    ) = MealPlanRequest(TargetPeriod.DAY, TargetNutrition(calories, 0.0, 0.0, 0.0), budgetMinor, mealTargets = targets.toList())

    @Test
    fun `each requested meal gets its calories and other meals are dropped`() {
        val request = day(900.0, 100_000, MealTarget(TargetPeriod.LUNCH, 600.0), MealTarget(TargetPeriod.DINNER, 300.0))

        val result = plan(request, meal("breakfast", 200), meal("lunch", 200), meal("dinner", 200))

        assertEquals(listOf(MealType.MEAL_TYPE_LUNCH, MealType.MEAL_TYPE_DINNER), result.meals.map { it.type })
        assertEquals(listOf(600.0, 300.0), result.meals.map { it.nutrition.calories })
        assertThrows(InvalidMenu::class.java) { plan(request, meal("lunch", 200)) }
    }

    @Test
    fun `several dishes of one meal share its calories in proportion`() {
        val request = day(600.0, 100_000, MealTarget(TargetPeriod.LUNCH, 600.0))

        val result = plan(request, meal("lunch", 100), meal("lunch", 200))

        assertEquals(listOf(MealType.MEAL_TYPE_LUNCH, MealType.MEAL_TYPE_LUNCH), result.meals.map { it.type })
        assertEquals(600.0, result.meals.sumOf { it.nutrition.calories }, 1.0)
        // Второе блюдо вдвое больше первого, и после подгонки это соотношение сохраняется.
        assertEquals(2.0, result.meals[1].nutrition.calories / result.meals[0].nutrition.calories, 0.05)
    }

    @Test
    fun `portions are reduced to the budget and a far too expensive menu is refused`() {
        val result = plan(day(600.0, 2_400), meal("lunch", 300))

        assertTrue(result.estimatedCostMinor <= 2_400, "cost ${result.estimatedCostMinor}")
        assertTrue(result.totalNutrition.calories in 440.0..480.0, "calories ${result.totalNutrition.calories}")
        assertThrows(InvalidMenu::class.java) { plan(day(600.0, 1_000), meal("lunch", 300)) }
    }

    @Test
    fun `calories of a menu without meal targets move to the total asked for`() {
        assertEquals(500.0, plan(day(500.0, 100_000), meal("lunch", 300)).totalNutrition.calories, 1.0)
    }
}
