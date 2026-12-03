package dev.andre.nutritionist.domain.model

import kotlinx.datetime.LocalDate

data class MenuDraftDay(val date: LocalDate, val meals: List<Recipe>)

/** Меню на несколько дат вместе с пожеланиями, по которым его составляли. */
data class MenuDraft(
    val days: List<MenuDraftDay>,
    /** Блюда, добавленные пользователем: замена дня их не убирает. */
    val ownDishIds: Set<RecipeId> = emptySet(),
    /** Номера дней (с единицы), где вместо ответа ИИ пришёл шаблон. */
    val templateDays: List<Int> = emptyList(),
    val targetCalories: Int,
    val budgetRub: Int,
    val query: String = "",
    val dietaryPreference: String = "",
)
