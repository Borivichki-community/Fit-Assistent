package dev.andre.nutritionist.catalog

import dev.andre.nutritionist.catalog.service.PublicationRules
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class PublicationRulesTest {
    private fun check(
        name: String = "Творог 5%",
        calories: Int = 121,
        proteins: Int = 17,
        fats: Int = 5,
        carbs: Int = 2,
    ) = PublicationRules.requirePublishable(
        name,
        BigDecimal(calories),
        BigDecimal(proteins),
        BigDecimal(fats),
        BigDecimal(carbs),
    )

    private fun refusal(block: () -> Unit): String = requireNotNull(assertThrows(IllegalArgumentException::class.java, block).message)

    @Test
    fun `honest card is publishable`() {
        assertDoesNotThrow { check() }
        // Water and vegetables have almost no energy to compare with.
        assertDoesNotThrow { check(name = "Огурец", calories = 15, proteins = 1, fats = 0, carbs = 3) }
    }

    @Test
    fun `energy must agree with macronutrients`() {
        assertTrue(refusal { check(calories = 10) }.contains("около 121 ккал"))
        assertTrue(refusal { check(calories = 600) }.contains("не сходится"))
        assertTrue(refusal { check(proteins = 60, fats = 30, carbs = 30, calories = 630) }.contains("100 г"))
        assertTrue(refusal { check(calories = 950, proteins = 0, fats = 100, carbs = 0) }.contains("900"))
    }

    @Test
    fun `alcohol may hold energy beyond macronutrients only in its category`() {
        fun vodka(category: String) =
            PublicationRules.requirePublishable(
                "Водка",
                BigDecimal(231),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                category,
            )

        assertTrue(refusal { vodka("OTHER") }.contains("Алкоголь"))
        assertDoesNotThrow { vodka("Алкоголь") }
        assertDoesNotThrow { vodka("ALCOHOL") }
    }

    @Test
    fun `name is one clean line without links or markup`() {
        assertEquals("Сыр твёрдый", PublicationRules.cleanName("  Сыр\n\u200Bтвёрдый\t "))
        assertTrue(refusal { check(name = "Лучшее на www.example.com") }.contains("ссылки"))
        assertTrue(refusal { check(name = "<b>Сыр</b>") }.contains("служебные"))
        assertTrue(refusal { check(name = "С") }.contains("символов"))
    }
}
