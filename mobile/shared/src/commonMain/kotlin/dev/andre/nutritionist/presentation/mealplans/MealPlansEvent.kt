package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.presentation.addmeal.NewCardKind
import dev.andre.nutritionist.domain.model.AccessMode
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.catalog.CatalogTab
import kotlinx.datetime.LocalDate

/** Данные, загружаемые при открытии экрана и повторном поиске. */
data class MealPlansSnapshot(
    val plans: List<MealPlanTemplate>,
    val recipes: List<Recipe>,
    val initialPlan: MealPlanTemplate? = null,
    val activePlanIds: List<MealPlanTemplateId> = emptyList(),
    val targets: PlanTargets = PlanTargets(),
    val favoriteIds: Set<String> = emptySet(),
    /** Сервер недоступен, планы взяты из памяти устройства. */
    val isFromCache: Boolean = false,
    /** План, на который вела ссылка или переход, открыть не удалось. */
    val isInitialPlanMissing: Boolean = false,
)

sealed interface MealPlansEvent {
    sealed interface Ui : MealPlansEvent {
        /** Переключатель «Питание | Упражнения» в «Моих планах». */
        data class KindSelected(val kind: dev.andre.nutritionist.domain.model.PlanKind) : Ui

        data class Load(
            val userId: UserId,
            val isCoach: Boolean,
            val initialPlanId: MealPlanTemplateId? = null,
            val clientPlansOnly: Boolean = false,
            val clientId: UserId? = null,
        ) : Ui

        data object AddSharedClicked : Ui
        data class SharedPlanPicked(val planId: MealPlanTemplateId) : Ui

        data object Retry : Ui
        data class TitleChanged(val value: String) : Ui
        data class DescriptionChanged(val value: String) : Ui
        data class DurationDaysSelected(val days: Int) : Ui
        data class AccessModeSelected(val mode: AccessMode) : Ui
        data class PriceRubChanged(val value: String) : Ui
        data class SearchQueryChanged(val value: String) : Ui
        data object SearchClicked : Ui
        /** Значок поиска в шапке: открыть или закрыть строку поиска планов. */
        data object SearchToggled : Ui
        data class CopyPlanClicked(val planId: MealPlanTemplateId) : Ui

        data class PlanSelected(val planId: MealPlanTemplateId) : Ui
        data class DaySelected(val day: Int) : Ui
        data class SlotToggled(val slot: MealType) : Ui

        data object NewPlanClicked : Ui
        data object EditClicked : Ui
        data object EditSaved : Ui
        data object MenuClicked : Ui
        data object SettingsClicked : Ui
        data object SettingsSaved : Ui
        data object SheetDismissed : Ui
        data object CreatePlanClicked : Ui

        data class AddDishClicked(val slot: MealType) : Ui
        /** «+» в слоте плана. */
        data class SlotAddClicked(val slot: MealType) : Ui
        data class AddFromCatalogClicked(val tab: CatalogTab) : Ui
        data object AddWithAiClicked : Ui
        data class CreateCardClicked(val kind: NewCardKind) : Ui
        /** «+» в сводке: составить меню на несколько дней плана. */
        data object GenerateDaysClicked : Ui
        /** Экран снова на виду: блюдо могли добавить из каталога или генератора. */
        data object Refresh : Ui
        data class DishPicked(val recipeId: RecipeId) : Ui
        data class ItemRemoveClicked(val itemId: MealPlanItemId) : Ui
        /** Добавить упражнение в выбранный день своего плана. */
        data object AddExerciseClicked : Ui
        data object UndoRemoveClicked : Ui
        data class ItemScaled(val itemId: MealPlanItemId, val portionsDelta: Double) : Ui
        data class FavoriteClicked(val itemId: MealPlanItemId) : Ui

        data class PublishPlanClicked(val planId: MealPlanTemplateId) : Ui
        data class UnpublishPlanClicked(val planId: MealPlanTemplateId) : Ui
        data class SetActiveClicked(val planId: MealPlanTemplateId) : Ui
        data class DeleteClicked(val planId: MealPlanTemplateId) : Ui
        data object DeleteConfirmed : Ui
        data class SubscribeToPlanClicked(val planId: MealPlanTemplateId) : Ui
        data class ApplyToDatesClicked(val planId: MealPlanTemplateId) : Ui
        data class ApplyDateToggled(val date: LocalDate) : Ui
        /** Дата из системного календаря: он отдаёт полночь по UTC. */
        data class ApplyDatePicked(val utcEpochMs: Long) : Ui
        data object ApplyDatesConfirmed : Ui

        data class PublishRecipeClicked(val recipeId: RecipeId) : Ui
        data class ForkRecipeClicked(val recipeId: RecipeId) : Ui
        data class LogRecipeToDiaryClicked(val recipeId: RecipeId) : Ui
        data object CreateQuickRecipeClicked : Ui
    }

    sealed interface Internal : MealPlansEvent {
        data class DataLoaded(val snapshot: MealPlansSnapshot) : Internal
        data class LoadFailed(val error: Throwable) : Internal
        /** Цены и порции блюд приходят после самой правки. */
        data class ExtrasLoaded(val extras: Map<MealPlanItemId, PlanItemExtras>) : Internal
        data class PlanSaved(
            val plan: MealPlanTemplate,
            val message: String? = null,
            val extras: Map<MealPlanItemId, PlanItemExtras> = emptyMap(),
        ) : Internal

        data class PlanDetailsLoaded(
            val plan: MealPlanTemplate,
            val extras: Map<MealPlanItemId, PlanItemExtras> = emptyMap(),
        ) : Internal

        data class PlanDeleted(val planId: MealPlanTemplateId) : Internal
        data class PlanShownChanged(val planId: MealPlanTemplateId, val isShown: Boolean) : Internal
        data class FavoriteChanged(val sourceId: String, val isFavorite: Boolean) : Internal
        data class RecipeUpdated(val recipe: Recipe, val message: String) : Internal
        data class ActionSucceeded(val message: String) : Internal
        data class ActionFailed(val error: Throwable) : Internal
    }
}
