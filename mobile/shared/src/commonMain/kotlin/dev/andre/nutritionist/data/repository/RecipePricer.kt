package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.domain.calculator.ProductPriceCalculator
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RegionId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Сервер не хранит цену рецепта: она считается на устройстве по средним ценам ингредиентов.
 * Без ответа о ценах рецепт возвращается как есть — цена не мешает его показать.
 */
class RecipePricer(
    private val prices: suspend (List<ProductId>, RegionId?) -> Result<Map<ProductId, Price>>,
    private val region: suspend () -> RegionId?,
    private val timeoutMillis: Long = PRICE_WAIT_MILLIS,
) {

    suspend fun price(recipe: Recipe): Recipe = price(listOf(recipe)).first()

    suspend fun price(recipes: List<Recipe>): List<Recipe> {
        val needing = recipes.filter(::needsPrice)
        if (needing.isEmpty()) return recipes
        val ids = needing.flatMap { recipe -> recipe.ingredients.mapNotNull { it.productId } }.distinct()
        if (ids.isEmpty()) return recipes.map(::fromIngredientCosts)
        val known = withTimeoutOrNull(timeoutMillis) {
            prices(ids, region()).getOrElse { error ->
                if (error is CancellationException) throw error
                emptyMap()
            }
        }.orEmpty()
        return recipes.map { recipe -> if (needsPrice(recipe)) withPrices(recipe, known) else recipe }
    }

    private fun needsPrice(recipe: Recipe): Boolean =
        recipe.estimatedCost.amountMinor <= 0L && recipe.ingredients.isNotEmpty()

    private fun fromIngredientCosts(recipe: Recipe): Recipe = withPrices(recipe, emptyMap())

    private fun withPrices(recipe: Recipe, known: Map<ProductId, Price>): Recipe {
        val ingredients = recipe.ingredients.map { ingredient ->
            if ((ingredient.cost?.amountMinor ?: 0L) > 0L) return@map ingredient
            val price = ingredient.productId?.let(known::get) ?: return@map ingredient
            val cost = ProductPriceCalculator.calculatePortionCost(price, ingredient.weightGrams)
            if (cost.amountMinor > 0L) ingredient.copy(cost = cost) else ingredient
        }
        val total = ingredients.sumOf { it.cost?.amountMinor ?: 0L }
        return if (total > 0L) {
            recipe.copy(ingredients = ingredients, estimatedCost = Money.fromMinor(total))
        } else {
            recipe
        }
    }

    private companion object {
        const val PRICE_WAIT_MILLIS = 2_000L
    }
}
