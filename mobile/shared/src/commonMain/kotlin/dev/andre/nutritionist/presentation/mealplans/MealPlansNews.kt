package dev.andre.nutritionist.presentation.mealplans

sealed interface MealPlansNews {
    data class ShowSnackbar(val message: String) : MealPlansNews
    data class ShowUndoRemove(val message: String, val actionLabel: String) : MealPlansNews
}
