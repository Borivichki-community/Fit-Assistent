package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.domain.model.AccessMode
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.presentation.model.DiaryMealSectionUiModel
import dev.andre.nutritionist.presentation.model.LinkShare
import kotlinx.datetime.LocalDate

data class PlanHeaderUiModel(
    val title: String,
    val subtitle: String,
    val planId: MealPlanTemplateId? = null,
    val isActive: Boolean = false,
    val canEdit: Boolean = false,
    /** null — делиться нечем: плана нет или он ещё не отправлен на сервер. */
    val share: LinkShare? = null,
)

data class PlanTabUiModel(
    val id: MealPlanTemplateId,
    val title: String,
    val isSelected: Boolean = false,
    val isActive: Boolean = false,
    val canDelete: Boolean = false,
)

data class PlanSummaryUiModel(
    val caloriesValue: String,
    val caloriesTargetLabel: String,
    val macrosLabel: String,
    val proteinsShare: Float,
    val fatsShare: Float,
    val carbsShare: Float,
    val totalCostLabel: String,
    val budgetLabel: String? = null,
    val canAddDish: Boolean = false,
    val canActivate: Boolean = false,
    val isActive: Boolean = false,
)

data class PlanDayUiModel(
    val number: Int,
    val label: String,
    val isSelected: Boolean,
    val hasItems: Boolean,
)

data class ApplyDateUiModel(val date: LocalDate, val label: String, val isSelected: Boolean)

data class PlanSectionUiModel(
    val section: DiaryMealSectionUiModel,
    val countLabel: String?,
)

data class SelectedPlanUiModel(
    val id: MealPlanTemplateId,
    val summary: PlanSummaryUiModel,
    val days: List<PlanDayUiModel>,
    val sections: List<PlanSectionUiModel>,
    val selectedDay: Int,
    val canEdit: Boolean,
    /** Упражнения дня плана: отдельный раздел «Тренировка». */
    val workout: List<PlanWorkoutItemUiModel> = emptyList(),
    /** План упражнений: вместо КБЖУ и бюджета — сводка тренировки. */
    val isWorkout: Boolean = false,
    /** «4 упражнения · 45 мин» для плана упражнений. */
    val workoutSummary: String = "",
    val workoutTitle: String = "",
)

data class PlanWorkoutItemUiModel(
    val id: dev.andre.nutritionist.domain.model.MealPlanItemId,
    val exerciseId: dev.andre.nutritionist.domain.model.ExerciseCardId?,
    val title: String,
    /** «30 мин». */
    val subtitle: String,
)

data class MealPlanCardUiModel(
    val id: MealPlanTemplateId,
    val title: String,
    val metaLabel: String,
    val canCopy: Boolean = false,
    val canSubscribe: Boolean = false,
    /** План упражнений помечается оранжевым, как упражнения в приложении. */
    val isWorkout: Boolean = false,
)

data class PlanRecipeOptionUiModel(
    val id: RecipeId,
    val title: String,
    val metaLabel: String,
    val canPublish: Boolean,
    val canFork: Boolean,
)

data class AccessOptionUiModel(
    val mode: AccessMode,
    val label: String,
    val isSelected: Boolean,
)

data class SlotOptionUiModel(
    val slot: MealType,
    val label: String,
    val isSelected: Boolean,
)

data class SharedPlanOptionUiModel(val id: MealPlanTemplateId, val title: String, val metaLabel: String)

sealed interface PlanSheetUiModel {
    data class SharedPlans(val plans: List<SharedPlanOptionUiModel>) : PlanSheetUiModel

    data class Create(
        val titleInput: String,
        val descriptionInput: String,
        val durationDays: Int,
        val accessOptions: List<AccessOptionUiModel>,
        val priceRubInput: String,
        val showPrice: Boolean,
    ) : PlanSheetUiModel

    data class Edit(val titleInput: String, val descriptionInput: String) : PlanSheetUiModel

    data class Menu(
        val planId: MealPlanTemplateId,
        val title: String,
        val selectedDay: Int,
        val canEdit: Boolean,
        val isPublic: Boolean,
        val canSetActive: Boolean,
        val canApply: Boolean,
        val canCopy: Boolean = false,
    ) : PlanSheetUiModel

    data class Settings(
        val planId: MealPlanTemplateId,
        val statusLabel: String,
        val isPublic: Boolean,
        val accessOptions: List<AccessOptionUiModel>,
        val priceRubInput: String,
        val showPrice: Boolean,
    ) : PlanSheetUiModel

    data class AddDish(
        val slots: List<SlotOptionUiModel>,
        val query: String,
        val recipes: List<PlanRecipeOptionUiModel>,
    ) : PlanSheetUiModel

    data class AddOptions(val slot: MealType, val title: String) : PlanSheetUiModel

    data class ApplyDates(
        val title: String,
        val hint: String,
        val days: List<ApplyDateUiModel>,
        val canConfirm: Boolean,
    ) : PlanSheetUiModel

    data class ConfirmDelete(val title: String) : PlanSheetUiModel
}

data class MealPlansUiState(
    val searchQuery: String = "",
    val isSubmitting: Boolean = false,
    val sheet: PlanSheetUiModel? = null,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data class Success(
            val header: PlanHeaderUiModel,
            val tabs: List<PlanTabUiModel> = emptyList(),
            val plan: SelectedPlanUiModel? = null,
            /** Результаты поиска планов. */
            val community: List<MealPlanCardUiModel> = emptyList(),
            val isSearchOpen: Boolean = false,
            /** У клиента можно добавить план из общих. */
            val canAddShared: Boolean = false,
        ) : Content

        data class Error(val message: String) : Content
    }
}
