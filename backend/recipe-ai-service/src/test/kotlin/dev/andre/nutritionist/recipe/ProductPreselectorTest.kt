package dev.andre.nutritionist.recipe

import dev.andre.nutritionist.recipe.domain.model.CatalogProduct
import dev.andre.nutritionist.recipe.domain.model.ProductId
import dev.andre.nutritionist.recipe.domain.service.CatalogCandidate
import dev.andre.nutritionist.recipe.domain.service.ProductPreselector
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProductPreselectorTest {
    private fun candidate(
        name: String,
        category: String,
        price: Long = 1_000,
        proteins: Double = 10.0,
    ) = CatalogCandidate(
        CatalogProduct(
            id = ProductId(name),
            name = name,
            caloriesPer100g = 100.0,
            proteinsPer100g = proteins,
            fatsPer100g = 1.0,
            carbsPer100g = 1.0,
            pricePer100gMinor = price,
        ),
        category,
    )

    private val catalog =
        listOf(
            candidate("Арахис жареный", "GRAIN"),
            candidate("Гречневая крупа", "GRAIN"),
            candidate("Брокколи", "VEGETABLE"),
            candidate("Молоко 2,5%", "DAIRY"),
            candidate("Куриное филе", "POULTRY"),
            candidate("Икра красная", "FISH", price = 90_000),
        )

    private fun select(
        note: String = "",
        preferred: Set<ProductId> = emptySet(),
        budget: Long = 20_000,
        limit: Int = ProductPreselector.LIMIT,
    ) = ProductPreselector.select(catalog, preferred, note, budget, limit).map { it.name }

    @Test
    fun `wishes come first and excluded foods disappear`() {
        val names = select(note = "Без лактозы, больше овощей и курицу")

        assertEquals(setOf("Брокколи", "Куриное филе"), names.take(2).toSet())
        assertTrue("Молоко 2,5%" !in names, names.toString())
    }

    @Test
    fun `a short list takes one product from every category`() {
        val names = select(limit = 4)

        assertEquals(4, names.size)
        assertEquals(1, names.count { it == "Арахис жареный" || it == "Гречневая крупа" })
    }

    @Test
    fun `unaffordable products are skipped unless asked for`() {
        assertTrue("Икра красная" !in select())
        assertEquals("Икра красная", select(preferred = setOf(ProductId("Икра красная"))).first())
    }

    @Test
    fun `generator service words do not count as wishes`() {
        val plain = select()

        assertEquals(plain, select(note = "Меню на день 2 из 7. Сделай его разнообразным."))
    }
}
