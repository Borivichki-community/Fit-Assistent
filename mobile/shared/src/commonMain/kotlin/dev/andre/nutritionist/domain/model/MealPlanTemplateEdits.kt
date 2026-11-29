package dev.andre.nutritionist.domain.model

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

private fun MealPlanTemplate.withItems(items: List<MealPlanItem>): MealPlanTemplate = copy(
    days = items
        .groupBy { it.dayNumber }
        .entries
        .sortedBy { it.key }
        .map { (dayNumber, dayItems) -> MealPlanDay(dayNumber = dayNumber, items = dayItems) },
)
