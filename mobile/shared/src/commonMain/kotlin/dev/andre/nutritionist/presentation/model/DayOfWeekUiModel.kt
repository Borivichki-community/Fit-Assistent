package dev.andre.nutritionist.presentation.model

import dev.andre.nutritionist.domain.model.MealType
import kotlinx.datetime.LocalDate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId

/**
 * UI-модель дня в 7-дневной календарной полосе дневника.
 */
data class DayOfWeekUiModel(
    val date: LocalDate,
    val dateEpochMs: Long,
    val dayOfWeekName: String,
    val dayOfMonth: String,
    val isSelected: Boolean = false,
    val isToday: Boolean = false,
    val hasLoggedMeals: Boolean = false,
)

/**
 * UI-модель ячейки дня в развёрнутом месячном календаре дневника.
 */
data class CalendarMonthDayUiModel(
    val date: LocalDate,
    val dateEpochMs: Long,
    val dayNumberLabel: String,
    val isCurrentMonth: Boolean,
    val isSelected: Boolean = false,
    val isToday: Boolean = false,
    val hasLoggedMeals: Boolean = false,
)

/**
 * UI-модель секции приёма пищи на экране дневника.
 */
data class DiaryMealSectionUiModel(
    val type: MealType,
    val title: String,
    val caloriesTotal: Int = 0,
    val caloriesLabel: String = "0 ккал",
    val entries: List<MealRecordUiModel> = emptyList(),
    val isExpanded: Boolean = true,
    /** Не null только у раскрытого слота, в котором есть блюда. */
    val summaryLabel: String? = null,
)

/**
 * UI-модель чипа активного плана питания («Мои планы»).
 */
data class ActivePlanChipUiModel(
    val id: MealPlanTemplateId,
    val title: String,
    val isPrimaryAccent: Boolean,
)
