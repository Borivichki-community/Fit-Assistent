package dev.andre.nutritionist.recipe.persistence.repository

import dev.andre.nutritionist.recipe.domain.model.MenuIngredient
import dev.andre.nutritionist.recipe.domain.model.TargetNutrition
import dev.andre.nutritionist.recipe.domain.service.ReadyDish
import dev.andre.nutritionist.recipe.domain.service.ReadyDishSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.springframework.stereotype.Component
import java.math.BigDecimal
import kotlin.math.roundToInt

/** Системные рецепты приложения вместе с составом. */
@Component
class SystemDishSource(
    private val recipes: RecipeRepository,
    private val recipeIoDispatcher: CoroutineDispatcher,
) : ReadyDishSource {
    override suspend fun dishes(): List<ReadyDish> =
        withContext(recipeIoDispatcher) {
            recipes
                .findWithIngredientsByAuthorTypeAndVisibility("SYSTEM", "PUBLIC")
                .distinctBy { it.id }
                .sortedBy { it.title }
                .map { recipe ->
                    ReadyDish(
                        title = recipe.title,
                        instructions = recipe.instructions.orEmpty(),
                        ingredients =
                            recipe.ingredients.map { item ->
                                MenuIngredient(
                                    productId = item.productId?.toString().orEmpty(),
                                    name = item.productNameSnapshot,
                                    grams = item.weightGrams.toDouble().roundToInt(),
                                    per100g =
                                        TargetNutrition(
                                            calories = item.caloriesPer100g.orZero(),
                                            proteinsGrams = item.proteinsPer100g.orZero(),
                                            fatsGrams = item.fatsPer100g.orZero(),
                                            carbsGrams = item.carbsPer100g.orZero(),
                                        ),
                                )
                            },
                    )
                }
        }

    private fun BigDecimal?.orZero(): Double = this?.toDouble() ?: 0.0
}
