package dev.andre.nutritionist.domain.model

import kotlin.uuid.Uuid

/** Скопировать себе можно только открытый бесплатный план: платные и назначенные так не раздаются. */
val MealPlanTemplate.isFreeToCopy: Boolean
    get() = visibility == ContentVisibility.PUBLIC && accessMode == AccessMode.FREE

/** Личная копия плана для [owner]: новые идентификаторы, закрытая и бесплатная. */
fun MealPlanTemplate.copyFor(
    owner: UserId,
    ownerType: RecipeAuthorType,
    newId: MealPlanTemplateId = MealPlanTemplateId(Uuid.random().toString()),
): MealPlanTemplate = copy(
    id = newId,
    authorId = owner,
    authorType = ownerType,
    visibility = ContentVisibility.PRIVATE,
    accessMode = AccessMode.FREE,
    price = Money.ZERO,
    version = 0L,
    createdAt = null,
    updatedAt = null,
    days = days.map { day ->
        day.copy(items = day.items.map { it.copy(id = MealPlanItemId(Uuid.random().toString()), planId = newId) })
    },
)
