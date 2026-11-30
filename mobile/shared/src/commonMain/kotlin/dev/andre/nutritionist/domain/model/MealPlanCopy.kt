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
    clientId = null,
    days = days.map { day ->
        day.copy(items = day.items.map { it.copy(id = MealPlanItemId(Uuid.random().toString()), planId = newId) })
    },
)

/**
 * План тренера для клиентов — общий или составленный одному из них. Его место в разделе «Клиенты»:
 * в личных планах тренера и в его дневнике такого плана нет.
 */
fun MealPlanTemplate.isCoachingPlanOf(userId: UserId): Boolean =
    authorId == userId && accessMode == AccessMode.COACH_ASSIGNED

/** Копия плана тренера для одного клиента: общий план от неё не меняется. */
fun MealPlanTemplate.copyForClient(
    client: UserId,
    newId: MealPlanTemplateId = MealPlanTemplateId(Uuid.random().toString()),
): MealPlanTemplate = copyFor(authorId, authorType, newId).copy(
    accessMode = AccessMode.COACH_ASSIGNED,
    clientId = client,
)
