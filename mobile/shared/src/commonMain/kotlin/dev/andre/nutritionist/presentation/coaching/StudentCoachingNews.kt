package dev.andre.nutritionist.presentation.coaching

sealed interface StudentCoachingNews {
    data class ShowSnackbar(val message: String) : StudentCoachingNews
}
