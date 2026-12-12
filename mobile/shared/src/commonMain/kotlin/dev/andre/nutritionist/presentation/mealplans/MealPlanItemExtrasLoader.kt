package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.domain.calculator.ProductPriceCalculator
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.PlanItemType
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.firstOrNull

/**
 * Шаблон плана не хранит стоимость и вес порции, поэтому они рассчитываются
 * по рецептам и региональным ценам каталога. Недоступные значения остаются null.
 */
class MealPlanItemExtrasLoader(
    private val recipeCatalogRepository: RecipeCatalogRepository,
    private val catalogRepository: CatalogRepository? = null,
) {

    suspend fun load(plan: MealPlanTemplate, regionId: RegionId?): Map<MealPlanItemId, PlanItemExtras> {
        val items = plan.days.flatMap { it.items }
        if (items.isEmpty()) return emptyMap()

        val recipes: Map<String, Recipe?> = items
            .filter { it.itemType == PlanItemType.RECIPE }
            .map { it.itemId }
            .distinct()
            .associateWith { id -> recipe(RecipeId(id)) }

        val productIds = items.filter { it.itemType == PlanItemType.PRODUCT }.map { ProductId(it.itemId) } +
            recipes.values.filterNotNull().flatMap { recipe -> recipe.ingredients.mapNotNull { it.productId } }
        val prices = productIds.distinct().takeIf { it.isNotEmpty() }
            ?.let { ids -> catalogRepository?.getAveragePriceItems(ids, regionId = regionId) }
            ?.getOrElse { error ->
                if (error is CancellationException) throw error
                emptyMap()
            }
            .orEmpty()

        // Вес штуки берётся из карточек на устройстве: ради подписи сервер не опрашивается.
        val pieceWeights = catalogRepository?.let { catalog ->
            (catalog.observeFavoriteProducts().firstOrNull().orEmpty() + catalog.observeDeviceProducts().firstOrNull().orEmpty())
                .mapNotNull { product -> product.pieceWeightGrams?.let { product.id.raw to it } }
                .toMap()
        }.orEmpty()

        fun productCost(item: MealPlanItem): Money? =
            prices[ProductId(item.itemId)]?.let { ProductPriceCalculator.calculatePortionCost(it, item.weightGrams) }

        fun recipeCost(item: MealPlanItem, recipe: Recipe?): Money? {
            val source = recipe ?: return null
            val weight = source.weight()
            if (weight <= 0.0) return null
            val ingredientCosts = source.ingredients.map { ingredient ->
                ingredient.cost ?: ingredient.productId?.let(prices::get)
                    ?.let { ProductPriceCalculator.calculatePortionCost(it, ingredient.weightGrams) }
            }
            val total = when {
                ingredientCosts.isNotEmpty() && ingredientCosts.all { it != null } ->
                    Money.fromMinor(ingredientCosts.sumOf { it?.amountMinor ?: 0L })
                source.estimatedCost.amountMinor > 0L -> source.estimatedCost
                else -> return null
            }
            return total * (item.weightGrams / weight)
        }

        return items.associate { item ->
            val extras = when (item.itemType) {
                PlanItemType.RECIPE -> {
                    val recipe = recipes[item.itemId]
                    PlanItemExtras(
                        cost = item.estimatedCost ?: recipeCost(item, recipe),
                        portionWeightGrams = recipe?.let { it.weight() / it.servingsCount.coerceAtLeast(1) }
                            ?.takeIf { it > 0.0 },
                    )
                }
                PlanItemType.PRODUCT -> PlanItemExtras(
                    cost = item.estimatedCost ?: productCost(item),
                    portionWeightGrams = pieceWeights[item.itemId] ?: PRODUCT_PORTION_GRAMS,
                    isCountedInPieces = item.itemId in pieceWeights,
                )
                PlanItemType.UNSPECIFIED, PlanItemType.EXERCISE -> PlanItemExtras(cost = item.estimatedCost)
            }
            item.id to extras
        }
    }

    private suspend fun recipe(id: RecipeId): Recipe? =
        recipeCatalogRepository.getRecipeById(id).getOrElse { error ->
            if (error is CancellationException) throw error
            null
        }

    private fun Recipe.weight(): Double =
        totalWeightGrams.takeIf { it > 0.0 } ?: ingredients.sumOf { it.weightGrams }

    private companion object {
        const val PRODUCT_PORTION_GRAMS = 100.0
    }
}
