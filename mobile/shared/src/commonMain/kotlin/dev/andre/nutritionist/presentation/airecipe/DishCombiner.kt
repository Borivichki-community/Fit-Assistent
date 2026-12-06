package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.calculator.RecipeNutritionCalculator
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Recipe

/** Собирает блюда одного приёма пищи в одну карточку и следит, чтобы у неё была цена. */
internal object DishCombiner {
    private const val MAX_TITLE = 120
    private const val NEW_LINE = "\n"

    fun combine(dishes: List<Recipe>): Recipe {
        val first = dishes.first()
        if (dishes.size == 1) return withCost(first)
        val ingredients = dishes.flatMap { it.ingredients }
        val summary = RecipeNutritionCalculator.calculateSummary(ingredients)
        return withCost(
            first.copy(
                title = dishes.joinToString(" + ") { it.title }.take(MAX_TITLE),
                ingredients = ingredients,
                nutrition = summary.nutritionPer100g,
                totalWeightGrams = summary.totalWeightGrams,
                servingsCount = 1,
                estimatedCost = Money.fromMinor(dishes.sumOf { it.estimatedCost.amountMinor }),
                cookingTimeMinutes = dishes.maxOf { it.cookingTimeMinutes },
                instructions = dishes
                    .mapNotNull { dish -> dish.instructions?.takeIf(String::isNotBlank)?.let { "${dish.title}: $it" } }
                    .joinToString(NEW_LINE)
                    .ifBlank { null },
            ),
        )
    }

    /** Цена блюда нужна дневнику и статистике: без неё запись показывает 0 ₽. Берём сумму цен продуктов, если своей цены нет. */
    fun withCost(recipe: Recipe): Recipe {
        if (recipe.estimatedCost.amountMinor > 0L) return recipe
        val fromIngredients = recipe.ingredients.sumOf { it.cost?.amountMinor ?: 0L }
        return if (fromIngredients > 0L) recipe.copy(estimatedCost = Money.fromMinor(fromIngredients)) else recipe
    }
}
