package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.presentation.model.ActivePlanChipUiModel
import dev.andre.nutritionist.presentation.model.DailyNutritionUiModel
import dev.andre.nutritionist.presentation.model.DayOfWeekUiModel
import dev.andre.nutritionist.presentation.model.DiaryMealSectionUiModel
import dev.andre.nutritionist.presentation.model.MealRecordUiModel
import kotlinx.datetime.LocalDate

data class DiaryUiState(
    val selectedDateEpochMs: Long = 0L,
    val selectedDateLabel: String = "",
    val monthYearLabel: String = "",
    val weekNumberLabel: String = "",
    val weekDays: List<DayOfWeekUiModel> = emptyList(),
    val loggedDates: Set<LocalDate> = emptySet(),
    val activePlans: List<ActivePlanChipUiModel> = emptyList(),
    /** Не null, пока открыт выбор плана по кнопке «+». */
    val planPicker: List<ActivePlanChipUiModel>? = null,
    /** Не null, пока выбираются даты многодневного плана. */
    val planCalendar: PlanCalendarUiModel? = null,
    val items: List<MealRecordUiModel> = emptyList(),
    val mealSections: List<DiaryMealSectionUiModel> = emptyList(),
    val dailySummary: DailyNutritionUiModel = DailyNutritionUiModel(),
    val showCompleteProfileBanner: Boolean = false,
    val isCopyDayOpen: Boolean = false,
    /** Не null, пока открыта шторка «План из этого дня». */
    val copyDay: CopyDayUiModel? = null,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data object Success : Content
        data object Empty : Content
        data class Error(val message: String) : Content
    }
}

data class PlanCalendarUiModel(
    val title: String,
    val counterLabel: String,
    val monthLabel: String,
    /** Недели по семь клеток, начиная с понедельника. */
    val weeks: List<List<PlanCalendarDayUiModel>>,
    val canConfirm: Boolean,
)

data class PlanCalendarDayUiModel(
    val date: LocalDate,
    val label: String,
    val isCurrentMonth: Boolean,
    val isSelected: Boolean,
    val isEnabled: Boolean,
)

/** Шторка «План из этого дня»: что уйдёт в план и под каким названием. */
data class CopyDayUiModel(
    val dateLabel: String,
    val suggestedTitle: String,
    val caloriesValue: String,
    val caloriesUnit: String = "ккал",
    val macrosLabel: String,
    val costLabel: String?,
    val meals: List<CopyDayMealUiModel>,
    /** Не null, если часть записей без карточки в план не попадёт. */
    val skippedLabel: String?,
)

data class CopyDayMealUiModel(
    val title: String,
    val countLabel: String,
    val caloriesLabel: String,
    val namesLabel: String,
)
