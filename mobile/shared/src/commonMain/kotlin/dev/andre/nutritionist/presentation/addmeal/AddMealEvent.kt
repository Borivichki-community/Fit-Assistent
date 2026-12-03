package dev.andre.nutritionist.presentation.addmeal

import dev.andre.nutritionist.domain.model.MealType

/**
 * События шторки добавления приёма пищи (@fitapp_4).
 */
sealed interface AddMealEvent {

    sealed interface Ui : AddMealEvent {
        data class Open(
            val mealType: MealType,
            val dateEpochMs: Long,
            val dailyTargetCalories: Int = 2000,
        ) : Ui

        data object Dismiss : Ui
        data object OpenCatalogAllClicked : Ui
        data object SavedFoodClicked : Ui
        data object AiGenerateClicked : Ui
        data object TakePhotoClicked : Ui
        data object VoiceAssistantClicked : Ui
        data class CreateCardClicked(val kind: NewCardKind) : Ui
    }
}
