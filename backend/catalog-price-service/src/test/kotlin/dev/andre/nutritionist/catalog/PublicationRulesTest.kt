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
    fun `doubtful nutrition is published but an empty card is not`() {
        assertDoesNotThrow { check(calories = 600) }
        assertDoesNotThrow { check(name = "Водка", calories = 231, proteins = 0, fats = 0, carbs = 0) }
        assertTrue(refusal { check(calories = 0, proteins = 0, fats = 0, carbs = 0) }.contains("БЖУ"))
    }

    @Test
    fun `name is one clean line without links or markup`() {
        assertEquals("Сыр твёрдый", PublicationRules.cleanName("  Сыр\n\u200Bтвёрдый\t "))
        assertTrue(refusal { check(name = "Лучшее на www.example.com") }.contains("ссылки"))
        assertTrue(refusal { check(name = "<b>Сыр</b>") }.contains("служебные"))
        assertTrue(refusal { check(name = "С") }.contains("символов"))
    }
}
