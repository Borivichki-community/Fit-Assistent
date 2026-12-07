package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.domain.model.MealRecordId

import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.model.DailyNutritionUiModel
import dev.andre.nutritionist.presentation.model.MealRecordUiModel
import kotlinx.datetime.LocalDate

data class DiaryState(
    val selectedDateEpochMs: Long = 0L,
    val currentUserId: UserId? = null,
    val items: List<MealRecordUiModel> = emptyList(),
    val dailySummary: DailyNutritionUiModel = DailyNutritionUiModel(),
    val expandedMeals: Set<MealType> = MealType.entries.toSet(),
    val loggedDatesInWeek: Set<LocalDate> = emptySet(),
    val favoriteProductIds: Set<ProductId> = emptySet(),
    val favoriteRecipeIds: Set<RecipeId> = emptySet(),
    val lastDeletedRecord: MealRecord? = null,
    /** Продукты записей, карточки которых уже запрошены у сервера. */
    val requestedProductCards: Set<String> = emptySet(),
    /** Блюда записей, состав которых уже запрошен у сервера. */
    val requestedRecipeCards: Set<String> = emptySet(),
    /** Записи, цену которых уже пробовали досчитать. */
    val requestedPrices: Set<MealRecordId> = emptySet(),
    val showCompleteProfileBanner: Boolean = false,
    /** Планы, отмеченные к показу, и те сохранённые, что ещё можно добавить. */
    val shownPlans: List<MealPlanTemplate> = emptyList(),
    val hiddenPlans: List<MealPlanTemplate> = emptyList(),
    val isPlanPickerOpen: Boolean = false,
    /** Открыто окно названия плана, который собирается из этого дня. */
    val isCopyDayOpen: Boolean = false,
    /** Открытый выбор дат для многодневного плана. */
    val planCalendar: PlanCalendar? = null,
    val isApplyingPlan: Boolean = false,
    val content: Content = Content.Loading,
) {
    /** Нужно выбрать ровно столько дат, на сколько дней рассчитан [plan]. */
    data class PlanCalendar(
        val plan: MealPlanTemplate,
        val selected: Set<LocalDate>,
        val monthEpochMs: Long,
    )

    sealed interface Content {
        data object Loading : Content
        data object Success : Content
        data object Empty : Content
        data class Error(val message: String) : Content
    }
}
