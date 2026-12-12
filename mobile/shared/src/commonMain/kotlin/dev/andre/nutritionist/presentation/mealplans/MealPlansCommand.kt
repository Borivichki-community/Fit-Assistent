package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.domain.model.AccessMode
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate

sealed interface MealPlansCommand {
    data class LoadAll(
        val userId: UserId,
        val query: String,
        val initialPlanId: MealPlanTemplateId?,
        val clientPlansOnly: Boolean = false,
    ) : MealPlansCommand

    data class CreatePlan(
        val authorId: UserId,
        val isCoach: Boolean,
        val title: String,
        val description: String,
        val durationDays: Int,
        val accessMode: AccessMode,
        val priceMinor: Long,
        val visibility: ContentVisibility,
        val clientId: UserId? = null,
        val kind: dev.andre.nutritionist.domain.model.PlanKind = dev.andre.nutritionist.domain.model.PlanKind.MEAL,
    ) : MealPlansCommand

    data class UpdatePlan(val plan: MealPlanTemplate, val message: String?) : MealPlansCommand
    data class LoadPlanDetails(val planId: MealPlanTemplateId) : MealPlansCommand
    data class AddDish(
        val userId: UserId,
        val planId: MealPlanTemplateId,
        val dayNumber: Int,
        val slot: MealType,
        val recipe: Recipe,
    ) : MealPlansCommand

    data class DeletePlan(val planId: MealPlanTemplateId) : MealPlansCommand
    data class SetPlanShown(val planId: MealPlanTemplateId, val isShown: Boolean) : MealPlansCommand
    data class ToggleFavorite(val item: MealPlanItem) : MealPlansCommand
    data class SubscribeToPlan(val userId: UserId, val planId: MealPlanTemplateId) : MealPlansCommand
    data class ApplyPlanToDates(val plan: MealPlanTemplate, val dates: List<LocalDate>) : MealPlansCommand
    data class CopyPlan(val userId: UserId, val isCoach: Boolean, val planId: MealPlanTemplateId) : MealPlansCommand
    data class PublishRecipe(val recipeId: RecipeId) : MealPlansCommand
    data class CopyToClient(val planId: MealPlanTemplateId, val clientId: UserId) : MealPlansCommand
    data class ForkRecipe(val recipeId: RecipeId) : MealPlansCommand
    data class LogRecipeToDiary(val recipe: Recipe) : MealPlansCommand
    data class CreateQuickRecipe(val authorId: UserId, val isCoach: Boolean) : MealPlansCommand
}
