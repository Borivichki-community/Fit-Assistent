package dev.andre.nutritionist.domain.model

import dev.andre.nutritionist.domain.calculator.NutritionCalculator
import dev.andre.nutritionist.domain.calculator.ProductPriceCalculator
import dev.andre.nutritionist.domain.calculator.RecipeNutritionCalculator

/** Блюда выбранного дня плана; дни без блюд в агрегате отсутствуют. */
fun MealPlanTemplate.itemsOfDay(dayNumber: Int): List<MealPlanItem> =
    days.firstOrNull { it.dayNumber == dayNumber }?.items.orEmpty()

fun MealPlanTemplate.findItem(id: MealPlanItemId): MealPlanItem? =
    days.firstNotNullOfOrNull { day -> day.items.firstOrNull { it.id == id } }

fun MealPlanTemplate.withoutItem(id: MealPlanItemId): MealPlanTemplate =
    withItems(days.flatMap { it.items }.filterNot { it.id == id })

/** Добавляет блюдо или заменяет блюдо с тем же идентификатором. */
fun MealPlanTemplate.withItem(item: MealPlanItem): MealPlanTemplate {
    val items = days.flatMap { it.items }
    val updated = if (items.any { it.id == item.id }) {
        items.map { if (it.id == item.id) item else it }
    } else {
        items + item
    }
    return withItems(updated)
}

/** Блюда с этим продуктом переходят на копию с пересчётом порции; null, если таких блюд нет. */
fun MealPlanTemplate.withProductReplaced(originId: ProductId, copy: Product): MealPlanTemplate? =
    withReplaced(PlanItemType.PRODUCT, originId.raw) { item ->
        item.copy(
            itemId = copy.id.raw,
            nameSnapshot = copy.name,
            nutrition = NutritionCalculator.calculatePortion(copy.nutritionPer100g, item.weightGrams),
            estimatedCost = copy.prices.firstOrNull()?.price
                ?.let { ProductPriceCalculator.calculatePortionCost(it, item.weightGrams) }
                ?: item.estimatedCost,
        )
    }

/** То же для рецепта. */
fun MealPlanTemplate.withRecipeReplaced(originId: RecipeId, copy: Recipe): MealPlanTemplate? =
    withReplaced(PlanItemType.RECIPE, originId.raw) { item ->
        item.copy(
            itemId = copy.id.raw,
            nameSnapshot = copy.title,
            nutrition = RecipeNutritionCalculator.calculatePortion(copy.nutrition, item.weightGrams),
            estimatedCost = RecipeNutritionCalculator.calculatePortionCost(
                totalCost = copy.estimatedCost,
                totalWeightGrams = copy.totalWeightGrams,
                portionWeightGrams = item.weightGrams,
            ) ?: item.estimatedCost,
        )
    }

private fun MealPlanTemplate.withReplaced(
    type: PlanItemType,
    originId: String,
    transform: (MealPlanItem) -> MealPlanItem,
): MealPlanTemplate? {
    val items = days.flatMap { it.items }
    fun isOrigin(item: MealPlanItem) = item.itemType == type && item.itemId == originId
    if (items.none(::isOrigin)) return null
    return withItems(items.map { if (isOrigin(it)) transform(it) else it })
}

private fun MealPlanTemplate.withItems(items: List<MealPlanItem>): MealPlanTemplate = copy(
    days = items
        .groupBy { it.dayNumber }
        .entries
        .sortedBy { it.key }
        .map { (dayNumber, dayItems) -> MealPlanDay(dayNumber = dayNumber, items = dayItems) },
)
