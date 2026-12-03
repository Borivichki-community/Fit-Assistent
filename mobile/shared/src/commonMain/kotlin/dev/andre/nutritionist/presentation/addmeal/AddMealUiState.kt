package dev.andre.nutritionist.presentation.addmeal

import dev.andre.nutritionist.domain.model.MealType

/**
 * UI-состояние шторки добавления приёма пищи (@fitapp_4).
 */
data class AddMealUiState(
    val mealType: MealType = MealType.LUNCH,
    val mealTypeTitle: String = "Дневной приём",
    val content: Content = Content.Ready,
) {
    sealed interface Content {
        data object Ready : Content
    }
}
