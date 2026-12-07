package dev.andre.nutritionist.recipe

import dev.andre.nutritionist.recipe.persistence.entity.RecipeIngredientEntity
import dev.andre.nutritionist.recipe.domain.service.CardMark
import dev.andre.nutritionist.recipe.domain.service.CardMarkCounts
import dev.andre.nutritionist.recipe.domain.service.CardMarkService
import dev.andre.nutritionist.recipe.domain.service.MarkedCard
import dev.andre.nutritionist.recipe.persistence.entity.RecipeEntity
import dev.andre.nutritionist.recipe.persistence.repository.RecipeRepository
import dev.andre.nutritionist.recipe.persistence.repository.RecipeSearchCriteria
import dev.andre.nutritionist.recipe.persistence.repository.RecipeSearchRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.math.BigDecimal
import java.util.UUID

class CardMarkIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var marks: CardMarkService

    @Autowired
    private lateinit var recipes: RecipeRepository

    @Autowired
    private lateinit var search: RecipeSearchRepository

    private fun recipe(
        title: String,
        author: String,
        visibility: String = "PUBLIC",
    ): RecipeEntity =
        recipes.save(
            RecipeEntity(
                id = UUID.randomUUID(),
                authorType = "USER",
                authorId = author,
                originRecipe = null,
                title = title,
                description = null,
                instructions = null,
                visibility = visibility,
                servingsCount = 1,
                totalWeightG = BigDecimal("100.00"),
                caloriesPer100g = BigDecimal("100.00"),
                proteinsPer100g = BigDecimal("10.00"),
                fatsPer100g = BigDecimal("5.00"),
                carbsPer100g = BigDecimal("10.00"),
            ).apply {
                // В каталоге ищутся только рецепты с составом.
                addIngredient(
                    RecipeIngredientEntity(
                        id = UUID.randomUUID(),
                        productId = null,
                        productNameSnapshot = "Овсянка",
                        weightGrams = BigDecimal("100.00"),
                        caloriesPer100g = BigDecimal("360.00"),
                        proteinsPer100g = BigDecimal("12.00"),
                        fatsPer100g = BigDecimal("6.00"),
                        carbsPer100g = BigDecimal("60.00"),
                    ),
                )
            },
        )

    @Test
    fun `one mark per reader is counted and the author cannot raise own card`() {
        val card = recipe("Marked ${UUID.randomUUID()}", "author-marks")

        repeat(2) { marks.setMark(MarkedCard.RECIPE, card.id, "reader", CardMark.LIKE, active = true) }
        marks.countCopy(MarkedCard.RECIPE, card.id, "reader")
        marks.countCopy(MarkedCard.RECIPE, card.id, "reader")
        val own = marks.setMark(MarkedCard.RECIPE, card.id, "author-marks", CardMark.LIKE, active = true)

        assertEquals(CardMarkCounts(likes = 1, copies = 1), own)
        val removed = marks.setMark(MarkedCard.RECIPE, card.id, "reader", CardMark.LIKE, active = false)
        assertEquals(CardMarkCounts(likes = 0, copies = 1), removed)
        val hidden = recipe("Hidden ${UUID.randomUUID()}", "author-marks", visibility = "PRIVATE")
        assertThrows(SecurityException::class.java) {
            marks.setMark(MarkedCard.RECIPE, hidden.id, "reader", CardMark.LIKE, active = true)
        }
    }

    @Test
    fun `popular recipes come first on every page`() {
        val marker = "Rank${UUID.randomUUID().toString().take(8)}"
        val plain = recipe("$marker A", "author-rank")
        val liked = recipe("$marker B", "author-rank")
        val copied = recipe("$marker C", "author-rank")
        marks.setMark(MarkedCard.RECIPE, liked.id, "reader", CardMark.LIKE, active = true)
        marks.countCopy(MarkedCard.RECIPE, copied.id, "reader")

        val pages = mutableListOf<UUID>()
        var token: String? = null
        do {
            val page = search.searchRecipes(RecipeSearchCriteria(query = marker, pageSize = 1, pageToken = token))
            pages += page.items.map { it.id }
            token = page.nextPageToken.takeIf { it.isNotEmpty() }
        } while (token != null)

        assertEquals(listOf(copied.id, liked.id, plain.id), pages)
    }
}
