package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.domain.model.MenuIngredient

/** Готовое блюдо каталога приложения: из него собирается запасное меню без ИИ. */
data class ReadyDish(
    val title: String,
    val instructions: String,
    val ingredients: List<MenuIngredient>,
)

fun interface ReadyDishSource {
    suspend fun dishes(): List<ReadyDish>

    companion object {
        val NONE = ReadyDishSource { emptyList() }
    }
}
