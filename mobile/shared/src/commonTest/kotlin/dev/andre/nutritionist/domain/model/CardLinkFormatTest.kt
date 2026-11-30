package dev.andre.nutritionist.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CardLinkFormatTest {

    private val appOnly = CardLinkFormat()
    private val withDomain = CardLinkFormat("cards.example.ru")

    private val links = listOf(
        CardLink.OfProduct(ProductId("7b0c1c8e-4a53-4f11-9d0a-0d6a2f6f1a10")),
        CardLink.OfRecipe(RecipeId("recipe_2")),
        CardLink.OfProfile(UserId("user-3")),
        CardLink.OfPlan(MealPlanTemplateId("plan-4")),
    )

    @Test
    fun `every kind of card survives a round trip with and without a domain`() {
        links.forEach { link ->
            val appUrl = assertNotNull(appOnly.url(link))
            val webUrl = assertNotNull(withDomain.url(link))

            assertEquals(link, appOnly.parse(appUrl))
            assertEquals(link, withDomain.parse(webUrl))
            // Ссылки, отправленные до появления домена, продолжают открываться.
            assertEquals(link, withDomain.parse(appUrl))
        }
        assertEquals("fitassistant://card/user/user-3", appOnly.url(links[2]))
        assertEquals("https://cards.example.ru/plan/plan-4", withDomain.url(links[3]))
    }

    @Test
    fun `additions of messengers and letter case of the host are tolerated`() {
        assertEquals(
            CardLink.OfRecipe(RecipeId("Abc")),
            withDomain.parse("  HTTPS://Cards.Example.RU/recipe/Abc/?utm_source=chat#top "),
        )
    }

    @Test
    fun `foreign and malformed addresses are refused`() {
        listOf(
            "https://cards.example.ru.evil.com/recipe/1",
            "https://evil.com/recipe/1",
            "http://cards.example.ru/recipe/1",
            "https://cards.example.ru/recipe",
            "https://cards.example.ru/recipe/1/edit",
            "https://cards.example.ru/unknown/1",
            "https://cards.example.ru/recipe/%2E%2E",
            "fitassistant://card/recipe/a b",
            "fitassistant://other/recipe/1",
            "fitassistant://card/recipe/local-1",
            "fitassistant://card/product/$DRAFT_CARD_ID",
        ).forEach { assertNull(withDomain.parse(it), it) }
        assertNull(appOnly.parse("https://cards.example.ru/recipe/1"))
    }

    @Test
    fun `a card that is not on the server has no link`() {
        assertNull(appOnly.url(CardLink.OfPlan(MealPlanTemplateId("local-1"))))
        assertNull(appOnly.url(CardLink.OfProduct(ProductId(DRAFT_CARD_ID))))
        assertNull(appOnly.url(CardLink.OfProfile(UserId(""))))
    }
}
