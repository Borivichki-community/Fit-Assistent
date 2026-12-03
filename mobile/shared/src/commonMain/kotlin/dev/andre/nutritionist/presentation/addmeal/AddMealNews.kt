package dev.andre.nutritionist.presentation.addmeal

import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.presentation.catalog.CatalogTab

/**
 * Разовые UI-события шторки добавления приёма пищи (@fitapp_4).
 */
sealed interface AddMealNews {
    data class NavigateToAiGenerator(
        val mealType: MealType,
        val dateEpochMs: Long,
        val targetCalories: Int,
    ) : AddMealNews

    data class NavigateToCatalog(
        val initialTab: CatalogTab,
        val mealType: MealType,
        val dateEpochMs: Long,
    ) : AddMealNews

    data class NavigateToCreate(
        val kind: NewCardKind,
        val mealType: MealType,
        val dateEpochMs: Long,
    ) : AddMealNews

    data object Dismiss : AddMealNews
    data class ShowSnackbar(val message: String) : AddMealNews
}
