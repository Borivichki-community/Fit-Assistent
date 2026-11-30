package dev.andre.nutritionist.domain.calculator

import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.presentation.productdetail.ProductDetailState
import dev.andre.nutritionist.presentation.productdetail.ProductDetailUiStateMapper
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NutritionCheckTest {

    private fun check(calories: Double, p: Double, f: Double, c: Double, category: String = "") =
        NutritionCheck.isConsistent(NutritionFacts(calories, p, f, c), category)

    @Test
    fun `calories must agree with macronutrients within the tolerance`() {
        assertTrue(check(121.0, 17.0, 5.0, 2.0))
        assertTrue(check(161.0, 17.0, 5.0, 2.0))
        assertFalse(check(162.0, 17.0, 5.0, 2.0))
        assertTrue(check(411.0, 6.0, 35.0, 52.0))
        assertFalse(check(250.0, 6.0, 35.0, 52.0))
        assertFalse(check(600.0, 60.0, 30.0, 30.0))
        assertFalse(check(950.0, 0.0, 100.0, 0.0))
    }

    @Test
    fun `alcohol may hold energy beyond macronutrients and an empty card is not marked`() {
        assertFalse(check(231.0, 0.0, 0.0, 0.0))
        assertTrue(check(231.0, 0.0, 0.0, 0.0, category = "Алкоголь"))
        assertTrue(check(0.0, 0.0, 0.0, 0.0))
    }

    @Test
    fun `card shows the mark only for doubtful values`() {
        val mapper = ProductDetailUiStateMapper()
        val doubtful = ProductDetailState(caloriesInput = "600", proteinsInput = "17", fatsInput = "5", carbsInput = "2")

        assertNotNull(mapper.map(doubtful).nutritionWarning)
        assertNull(mapper.map(doubtful.copy(caloriesInput = "121")).nutritionWarning)
    }
}
