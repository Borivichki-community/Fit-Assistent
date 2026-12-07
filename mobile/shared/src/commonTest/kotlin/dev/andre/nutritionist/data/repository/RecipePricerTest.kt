package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RecipeIngredient
import dev.andre.nutritionist.domain.model.RegionId
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class RecipePricerTest {
    private val chicken = ProductId("chicken")
    private val noodles = ProductId("noodles")
    private val region = RegionId("moscow")

    private fun recipe(cost: Money = Money.ZERO) = Recipe(
        id = RecipeId("soup"),
        title = "Суп",
        nutrition = NutritionFacts.ZERO,
        estimatedCost = cost,
        ingredients = listOf(
            RecipeIngredient(productId = chicken, name = "Курица", weightGrams = 200.0),
            RecipeIngredient(productId = noodles, name = "Вермишель", weightGrams = 50.0),
        ),
    )

    @Test
    fun `a recipe without a server cost gets the sum of its ingredient prices in the profile region`() = runTest {
        var askedRegion: RegionId? = null
        val pricer = RecipePricer(
            prices = { _, regionId ->
                askedRegion = regionId
                Result.success(
                    mapOf(
                        chicken to Price(Money.fromRubles(400.0), "KG"),
                        noodles to Price(Money.fromRubles(10.0), "100G"),
                    ),
                )
            },
            region = { region },
        )

        val priced = pricer.price(recipe())

        // 200 г курицы по 400 ₽/кг = 80 ₽, 50 г вермишели по 10 ₽/100 г = 5 ₽.
        assertEquals(Money.fromRubles(85.0), priced.estimatedCost)
        assertEquals(Money.fromRubles(80.0), priced.ingredients.first().cost)
        assertEquals(region, askedRegion)
    }

    @Test
    fun `a known cost and a failed price request leave the recipe as it is`() = runTest {
        var calls = 0
        val pricer = RecipePricer(
            prices = { _, _ ->
                calls++
                Result.failure(IllegalStateException("offline"))
            },
            region = { null },
        )

        assertEquals(Money.fromRubles(50.0), pricer.price(recipe(Money.fromRubles(50.0))).estimatedCost)
        assertEquals(0, calls)
        assertEquals(Money.ZERO, pricer.price(recipe()).estimatedCost)
    }
}
