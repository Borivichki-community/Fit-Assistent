package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.domain.model.CatalogProduct
import dev.andre.nutritionist.recipe.domain.model.ProductId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NoteKeywordsTest {
    private val catalog =
        listOf(
            candidate("Треска отварная", "FISH"),
            candidate("Говядина тушёная", "MEAT"),
            candidate("Куриная грудка", "POULTRY"),
            candidate("Молоко 2,5%", "DAIRY"),
            candidate("Яйцо куриное", "EGG"),
            candidate("Арахис жареный", "NUT"),
            candidate("Орехи грецкие", "NUT"),
            candidate("Картофель жареный", "VEGETABLE"),
            candidate("Картофель отварной", "VEGETABLE"),
            candidate("Овсяная каша на воде", "GRAIN"),
        )

    private fun candidate(
        name: String,
        category: String,
    ) = CatalogCandidate(CatalogProduct(ProductId(name), name, 100.0, pricePer100gMinor = 100), category)

    private fun excluded(note: String): Set<String> {
        val keywords = NoteKeywords.parse(note)
        return catalog.filter(keywords::excludes).map { it.product.name }.toSet()
    }

    private fun mentioned(note: String): Set<String> {
        val keywords = NoteKeywords.parse(note)
        return catalog.filter(keywords::mentions).map { it.product.name }.toSet()
    }

    @Test
    fun `a verb between the negation and the food does not swallow it`() {
        listOf("не люблю рыбу", "Не хочу рыбу", "рыбу не ем", "аллергия на рыбу", "я не очень люблю рыбу").forEach { note ->
            assertEquals(setOf("Треска отварная"), excluded(note), note)
            assertEquals(emptySet<String>(), mentioned(note), note)
        }
    }

    @Test
    fun `a negation covers the whole list after it`() {
        assertEquals(setOf("Молоко 2,5%", "Яйцо куриное"), excluded("без молока и яиц") - "Куриная грудка")
        assertEquals(setOf("Молоко 2,5%", "Яйцо куриное", "Орехи грецкие"), excluded("без молока, яиц и орехов"))
        // «Без мяса» убирает и птицу.
        val flesh = setOf("Треска отварная", "Говядина тушёная", "Куриная грудка")
        assertEquals(flesh, excluded("кроме рыбы и мяса"))
        assertEquals(flesh, excluded("рыбу и мясо не ем"))
    }

    @Test
    fun `wishes after a negation stay wishes`() {
        val note = "без молока и побольше курицы"

        assertEquals(setOf("Молоко 2,5%"), excluded(note))
        assertEquals(setOf("Куриная грудка", "Яйцо куриное"), mentioned(note))
        assertEquals(setOf("Куриная грудка", "Яйцо куриное"), mentioned("рыбу не люблю, хочу курицу"))
        assertEquals(setOf("Треска отварная"), excluded("хочу курицу, рыбу не люблю"))
        assertEquals(setOf("Куриная грудка", "Яйцо куриное"), mentioned("хочу курицу, рыбу не люблю"))
    }

    @Test
    fun `an adjective narrows the negation`() {
        assertEquals(setOf("Картофель жареный"), excluded("без жареного картофеля"))
    }

    @Test
    fun `a food group is recognised in a dish by the names of its foods`() {
        val keywords = NoteKeywords.parse("без мяса, рыбы и лактозы")

        val forbidden = listOf("Котлеты из говядины", "Треска с рисом", "Сыр российский", "Куриное филе")
        val allowed = listOf("Яйцо куриное", "Морковь сырая")

        forbidden.forEach { assertTrue(keywords.forbids(listOf(it)), it) }
        allowed.forEach { assertFalse(keywords.forbids(listOf(it)), it) }
    }

    @Test
    fun `quantities after not are not forbidden foods`() {
        assertEquals(emptySet<String>(), excluded("не дороже 300 рублей, не только курицу"))
        assertEquals(setOf("Овсяная каша на воде"), mentioned("овсянка"))
    }
}
