package dev.andre.nutritionist.presentation.addmeal

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.MealType

/**
 * Чистый маппер [AddMealState] -> [AddMealUiState].
 */
class AddMealUiStateMapper : UiStateMapper<AddMealState, AddMealUiState> {

    override fun map(state: AddMealState): AddMealUiState {
        val uiContent = when (state.content) {
            AddMealState.Content.Ready -> AddMealUiState.Content.Ready
        }
        return AddMealUiState(
            mealType = state.mealType,
            mealTypeTitle = state.mealType.toSlotTitle(),
            content = uiContent,
        )
    }

    private fun MealType.toSlotTitle(): String = when (this) {
        MealType.BREAKFAST -> "Утренний слот"
        MealType.LUNCH -> "Дневной приём"
        MealType.DINNER -> "Вечерний приём"
        MealType.SNACK -> "Перекус & Другое"
    }
}
