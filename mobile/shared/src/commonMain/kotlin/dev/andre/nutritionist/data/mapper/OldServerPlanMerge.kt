package dev.andre.nutritionist.data.mapper

import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.PlanItemType
import dev.andre.nutritionist.domain.model.PlanKind

/**
 * Слияние плана с сервера с копией на устройстве.
 *
 * Сервер 1.3 не знает вида плана (PlanKind) и пункта «упражнение»: вид приходит пустым и читается как
 * «питание», а упражнение сохраняется как неизвестный тип и возвращается UNSPECIFIED. Рецепты и продукты такой
 * сервер знает и отдаёт с их типом, поэтому UNSPECIFIED с сервера означает упражнение.
 */
internal object OldServerPlanMerge {

    fun merge(remote: MealPlanTemplate, device: MealPlanTemplate?): MealPlanTemplate {
        val deviceTypes = device?.days.orEmpty()
            .flatMap { it.items }
            .associate { it.id to it.itemType }
        val days = remote.days.map { day ->
            day.copy(items = day.items.map { item -> item.withType(deviceTypes[item.id]) })
        }
        val items = days.flatMap { it.items }
        val kind = when {
            remote.kind == PlanKind.WORKOUT -> PlanKind.WORKOUT
            device?.kind == PlanKind.WORKOUT -> PlanKind.WORKOUT
            // Без копии на устройстве (план от тренера) вид узнаётся по составу.
            items.isNotEmpty() && items.all { it.itemType == PlanItemType.EXERCISE } -> PlanKind.WORKOUT
            else -> remote.kind
        }
        return remote.copy(kind = kind, days = days)
    }

    private fun MealPlanItem.withType(onDevice: PlanItemType?): MealPlanItem = when {
        onDevice == PlanItemType.EXERCISE -> copy(itemType = PlanItemType.EXERCISE)
        itemType != PlanItemType.UNSPECIFIED -> this
        onDevice != null && onDevice != PlanItemType.UNSPECIFIED -> copy(itemType = onDevice)
        else -> copy(itemType = PlanItemType.EXERCISE)
    }
}
