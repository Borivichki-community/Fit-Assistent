package dev.andre.nutritionist.presentation.formatters

import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.productdetail.ProductDetailState
import dev.andre.nutritionist.presentation.productdetail.ProductDetailUiStateMapper
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DishShareTest {

    @Test
    fun `recipe is shared with its components and steps`() {
        val share = DishShareFormatter.recipe(
            title = "Каша \"Утро\"",
            description = "",
            steps = listOf("Сварить"),
            servings = 2,
            components = listOf(DishShareFormatter.Component("Овсянка", 80.0)),
            nutritionPer100g = NutritionFacts(120.0, 4.0, 2.0, 20.0),
            totalWeightGrams = 300.0,
            costLabel = null,
        )

        assertContains(share.text, "• Овсянка — ")
        assertContains(share.text, "1. Сварить")
        assertFalse(share.text.contains("Стоимость"))
        assertContains(share.json, "\"title\": \"Каша \\\"Утро\\\"\"")
        assertContains(share.json, "\"type\": \"recipe\"")
    }

    @Test
    fun `only a loaded card with a name can be shared and no ids leave the app`() {
        val mapper = ProductDetailUiStateMapper()
        val loaded = ProductDetailState(
            name = "Йогурт",
            currentUserId = UserId("secret-user"),
            authorId = UserId("secret-author"),
            content = ProductDetailState.Content.Ready(),
        )

        val share = assertNotNull(mapper.map(loaded).share)

        assertFalse((share.text + share.json).contains("secret"))
        assertNull(mapper.map(loaded.copy(name = " ")).share)
        assertNull(mapper.map(loaded.copy(content = ProductDetailState.Content.Loading)).share)
    }
}
