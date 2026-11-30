package dev.andre.nutritionist.recipe

import dev.andre.nutritionist.recipe.domain.service.RecipePublicationRules
import dev.andre.nutritionist.recipe.persistence.entity.RecipeEntity
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.UUID

class RecipePublicationRulesTest {
    private fun recipe(
        title: String = "Овсяная каша",
        calories: Int = 120,
        carbs: Int = 20,
    ) = RecipeEntity(
        id = UUID.randomUUID(),
        title = title,
        caloriesPer100g = BigDecimal(calories),
        carbsPer100g = BigDecimal(carbs),
    )

    private fun refusal(recipe: RecipeEntity): String =
        requireNotNull(
            assertThrows(IllegalArgumentException::class.java) { RecipePublicationRules.requirePublishable(recipe) }.message,
        )

    @Test
    fun `public recipe needs a clean title and possible nutrition`() {
        assertDoesNotThrow { RecipePublicationRules.requirePublishable(recipe()) }
        assertEquals("Каша с ягодами", RecipePublicationRules.cleanTitle(" Каша\n с​ ягодами "))
        assertTrue(refusal(recipe(title = "Смотри http://spam")).contains("ссылки"))
        assertTrue(refusal(recipe(calories = 0, carbs = 0)).contains("ингредиенты"))
        assertTrue(refusal(recipe(calories = 950)).contains("КБЖУ"))
        assertTrue(refusal(recipe(carbs = 130)).contains("КБЖУ"))
    }
}
