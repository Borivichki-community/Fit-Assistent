package dev.andre.nutritionist.presentation.addmeal

import dev.andre.nutritionist.domain.model.MealType

/**
 * Внутреннее состояние модального меню выбора способа добавления приёма пищи (@fitapp_4).
 */
data class AddMealState(
    val mealType: MealType = MealType.LUNCH,
    val dailyTargetCalories: Int = 2000,
    val selectedDateEpochMs: Long = 0L,
    val content: Content = Content.Ready,
) {
    sealed interface Content {
        data object Ready : Content
    }
}
