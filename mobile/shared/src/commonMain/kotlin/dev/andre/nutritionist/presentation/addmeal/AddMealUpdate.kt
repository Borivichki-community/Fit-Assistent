package dev.andre.nutritionist.presentation.addmeal

import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.presentation.catalog.CatalogTab

/**
 * Чистый синхронный редьюсер шторки добавления приёма пищи (@fitapp_4).
 */
class AddMealUpdate : DslUpdate<AddMealState, AddMealEvent, AddMealCommand, AddMealNews>() {

    override fun NextBuilder<AddMealState, AddMealCommand, AddMealNews>.update(event: AddMealEvent) {
        when (event) {
            is AddMealEvent.Ui.Open -> {
                state {
                    AddMealState(
                        mealType = event.mealType,
                        selectedDateEpochMs = event.dateEpochMs,
                        dailyTargetCalories = event.dailyTargetCalories,
                        content = AddMealState.Content.Ready,
                    )
                }
            }

            AddMealEvent.Ui.Dismiss -> {
                news(AddMealNews.Dismiss)
            }

            AddMealEvent.Ui.OpenCatalogAllClicked -> {
                news(
                    AddMealNews.NavigateToCatalog(
                        initialTab = CatalogTab.ALL_DISHES,
                        mealType = state.mealType,
                        dateEpochMs = state.selectedDateEpochMs,
                    ),
                )
            }

            AddMealEvent.Ui.SavedFoodClicked -> {
                news(
                    AddMealNews.NavigateToCatalog(
                        initialTab = CatalogTab.FAVORITES,
                        mealType = state.mealType,
                        dateEpochMs = state.selectedDateEpochMs,
                    ),
                )
            }

            AddMealEvent.Ui.AiGenerateClicked -> {
                val share = when (state.mealType) {
                    MealType.BREAKFAST -> 0.25
                    MealType.LUNCH -> 0.35
                    MealType.DINNER -> 0.30
                    MealType.SNACK -> 0.10
                }
                news(
                    AddMealNews.NavigateToAiGenerator(
                        mealType = state.mealType,
                        dateEpochMs = state.selectedDateEpochMs,
                        targetCalories = (state.dailyTargetCalories * share).toInt().coerceAtLeast(1),
                    ),
                )
            }

            AddMealEvent.Ui.TakePhotoClicked,
            AddMealEvent.Ui.VoiceAssistantClicked,
            -> {
                // Кнопки-заглушки по спецификации @fitapp_4
            }
        }
    }
}
