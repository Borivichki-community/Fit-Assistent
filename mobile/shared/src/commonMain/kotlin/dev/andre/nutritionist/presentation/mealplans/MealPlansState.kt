package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.domain.model.AccessMode
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate

/** Расчётные данные блюда плана, которых нет в самом шаблоне. */
data class PlanItemExtras(
    val cost: Money? = null,
    val portionWeightGrams: Double? = null,
    /** Порция этого продукта — одна штука. */
    val isCountedInPieces: Boolean = false,
)

data class PlanTargets(
    val calories: Int = DEFAULT_CALORIES,
    val dailyBudget: Money? = null,
) {
    companion object {
        const val DEFAULT_CALORIES = 2000
    }
}

sealed interface MealPlansSheet {
    data object Create : MealPlansSheet
    data object Edit : MealPlansSheet
    data object Menu : MealPlansSheet
    data object Settings : MealPlansSheet
    data class AddDish(val slot: MealType) : MealPlansSheet
    /** Выбор способа добавления — то же окно, что в дневнике. */
    data class AddOptions(val slot: MealType) : MealPlansSheet
    /** Выбор дат, на которые план переносится в дневник. */
    data class ApplyDates(val planId: MealPlanTemplateId, val dates: Set<LocalDate> = emptySet()) : MealPlansSheet
    data class ConfirmDelete(val planId: MealPlanTemplateId) : MealPlansSheet
    /** Общие планы, из которых клиенту делается копия. */
    data object SharedPlans : MealPlansSheet
}

data class PlanEditBackup(
    val plan: MealPlanTemplate,
    val itemExtras: Map<MealPlanItemId, PlanItemExtras>,
)

data class MealPlansState(
    val currentUserId: UserId = UserId(""),
    val isCoach: Boolean = false,
    val clientPlansOnly: Boolean = false,
    /** В разделе «Клиенты»: чьи планы показаны; null — общие. */
    val clientId: UserId? = null,
    /** Общие планы тренера, пока показаны планы клиента. */
    val sharedPlans: List<MealPlanTemplate> = emptyList(),
    val initialPlanId: MealPlanTemplateId? = null,
    val titleInput: String = "",
    val descriptionInput: String = "",
    val durationDays: Int = 7,
    val accessMode: AccessMode = AccessMode.FREE,
    val priceRubInput: String = "990",
    val visibility: ContentVisibility = ContentVisibility.PRIVATE,
    val searchQuery: String = "",
    val plans: List<MealPlanTemplate> = emptyList(),
    val selectedPlanId: MealPlanTemplateId? = null,
    /** Какие планы показаны: питания или упражнений. Новый план создаётся этого вида. */
    val kind: dev.andre.nutritionist.domain.model.PlanKind = dev.andre.nutritionist.domain.model.PlanKind.MEAL,
    val selectedDay: Int = 1,
    /** Планы, показанные в дневнике. */
    val activePlanIds: List<MealPlanTemplateId> = emptyList(),
    val collapsedSlots: Set<MealType> = emptySet(),
    val recipes: List<Recipe> = emptyList(),
    val itemExtras: Map<MealPlanItemId, PlanItemExtras> = emptyMap(),
    val favoriteIds: Set<String> = emptySet(),
    val targets: PlanTargets = PlanTargets(),
    val removedItem: MealPlanItem? = null,
    val isSearchOpen: Boolean = false,
    /** Как план выглядел до изменения, которое ещё не подтверждено сохранением. */
    val unsavedEdit: PlanEditBackup? = null,
    val sheet: MealPlansSheet? = null,
    val isSubmitting: Boolean = false,
    val content: Content = Content.Loading,
) {
    val selectedPlan: MealPlanTemplate?
        get() = plans.firstOrNull { it.id == selectedPlanId }

    fun isOwn(plan: MealPlanTemplate): Boolean = plan.authorId == currentUserId

    sealed interface Content {
        data object Loading : Content
        data object Loaded : Content
        data class Error(val message: String) : Content
    }
}
