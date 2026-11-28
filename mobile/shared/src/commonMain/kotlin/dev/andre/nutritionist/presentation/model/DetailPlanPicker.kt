package dev.andre.nutritionist.presentation.model

import dev.andre.nutritionist.domain.model.MealPlanTemplateId

import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.usecase.PlaceFoodInMealPlansUseCase

suspend fun loadDetailPlanPicker(
    placement: PlaceFoodInMealPlansUseCase?,
    userId: UserId?,
): DetailPlanPicker {
    if (placement == null || userId == null) return DetailPlanPicker.Error
    return placement.ownedPlans(userId).fold(
        onSuccess = { plans -> DetailPlanPicker.Ready(plans.map { DetailPlanPicker.Option(it.id, it.title) }) },
        onFailure = { DetailPlanPicker.Error },
    )
}

sealed interface DetailPlanPicker {
    data object Closed : DetailPlanPicker
    data object Loading : DetailPlanPicker
    data object Error : DetailPlanPicker
    data class Ready(val plans: List<Option>) : DetailPlanPicker

    data class Option(val id: MealPlanTemplateId, val title: String)
}
