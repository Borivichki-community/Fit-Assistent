package dev.andre.nutritionist.presentation.model

import dev.andre.nutritionist.domain.model.MealPlanTemplateId

import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.usecase.PlaceFoodInMealPlansUseCase
import dev.andre.nutritionist.domain.error.DomainError

suspend fun loadDetailPlanPicker(
    placement: PlaceFoodInMealPlansUseCase?,
    userId: UserId?,
): DetailPlanPicker {
    if (placement == null || userId == null) return DetailPlanPicker.Error
    val plans = placement.ownedPlans(userId).getOrElse { error ->
        if (error !is DomainError.NetworkUnavailable) return DetailPlanPicker.Error
        placement.savedOwnPlans(userId).ifEmpty { return DetailPlanPicker.Error }
    }
    return DetailPlanPicker.Ready(plans.map { DetailPlanPicker.Option(it.id, it.title) })
}

sealed interface DetailPlanPicker {
    data object Closed : DetailPlanPicker
    data object Loading : DetailPlanPicker
    data object Error : DetailPlanPicker
    data class Ready(val plans: List<Option>) : DetailPlanPicker

    data class Option(val id: MealPlanTemplateId, val title: String)
}
