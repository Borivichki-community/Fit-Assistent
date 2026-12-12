package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import dev.andre.nutritionist.presentation.formatters.MoneyFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter
import dev.andre.nutritionist.presentation.model.ActivePlanChipUiModel
import dev.andre.nutritionist.domain.model.datesNeeded
import dev.andre.nutritionist.domain.model.isRepeatable
import dev.andre.nutritionist.presentation.model.DiaryMealSectionUiModel
import dev.andre.nutritionist.presentation.model.MealRecordUiModel
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime

private const val DAYS_IN_WEEK = 7

class DiaryUiStateMapper(
    private val nowProvider: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
) : UiStateMapper<DiaryState, DiaryUiState> {

    override fun map(state: DiaryState): DiaryUiState {
        val uiContent = when (val c = state.content) {
            DiaryState.Content.Loading -> DiaryUiState.Content.Loading
            DiaryState.Content.Success -> DiaryUiState.Content.Success
            DiaryState.Content.Empty -> DiaryUiState.Content.Empty
            is DiaryState.Content.Error -> DiaryUiState.Content.Error(c.message)
        }
        val nowEpochMs = nowProvider()
        val effectiveDateEpochMs = if (state.selectedDateEpochMs > 0L) state.selectedDateEpochMs else nowEpochMs

        val dateLabel = DateFormatter.formatDayHeader(
            epochMs = effectiveDateEpochMs,
            nowEpochMs = nowEpochMs,
            timeZone = timeZone,
        )
        val monthYearLabel = DateFormatter.formatMonthYear(
            epochMs = effectiveDateEpochMs,
            timeZone = timeZone,
        )
        val weekNumberLabel = DateFormatter.formatMonthWeekLabel(
            epochMs = effectiveDateEpochMs,
            timeZone = timeZone,
        )
        val weekDays = DateFormatter.weekDaysForDate(
            selectedDateEpochMs = effectiveDateEpochMs,
            nowEpochMs = nowEpochMs,
            datesWithMeals = state.loggedDatesInWeek,
            timeZone = timeZone,
        )

        val mealSections = MealType.entries.map { mealType ->
            val slotEntries = state.items.filter { it.mealType == mealType }
            val slotCalories = slotEntries.sumOf { it.caloriesInt }
            DiaryMealSectionUiModel(
                type = mealType,
                title = mealType.toSlotTitle(),
                caloriesTotal = slotCalories,
                caloriesLabel = NutritionFormatter.formatCalories(slotCalories.toDouble()),
                entries = slotEntries,
                isExpanded = state.expandedMeals.contains(mealType),
                summaryLabel = slotEntries
                    .takeIf { it.isNotEmpty() && mealType in state.expandedMeals }
                    ?.let(::slotSummary),
            )
        }

        return DiaryUiState(
            selectedDateEpochMs = effectiveDateEpochMs,
            selectedDateLabel = dateLabel,
            monthYearLabel = monthYearLabel,
            weekNumberLabel = weekNumberLabel,
            weekDays = weekDays,
            loggedDates = state.loggedDatesInWeek,
            activePlans = state.shownPlans.mapIndexed { index, plan ->
                ActivePlanChipUiModel(plan.id, plan.title.uppercase(), isPrimaryAccent = index == 0)
            },
            planPicker = state.hiddenPlans
                .map { ActivePlanChipUiModel(it.id, it.title, isPrimaryAccent = false) }
                .takeIf { state.isPlanPickerOpen },
            planCalendar = state.planCalendar?.let(::calendar),
            items = state.items,
            mealSections = mealSections,
            dailySummary = state.dailySummary,
            showCompleteProfileBanner = state.showCompleteProfileBanner,
            isCopyDayOpen = state.isCopyDayOpen,
            copyDay = if (state.isCopyDayOpen) copyDay(state.items, effectiveDateEpochMs) else null,
            content = uiContent,
        )
    }

    private fun slotSummary(entries: List<MealRecordUiModel>): String {
        val total = entries.fold(NutritionFacts.ZERO) { acc, entry -> acc + entry.nutrition }
        val prices = entries.mapNotNull { it.cost }
        // Часть цен неизвестна — сумма помечается как приблизительная.
        val cost = prices.takeIf { it.isNotEmpty() }?.let { known ->
            val sum = MoneyFormatter.format(Money.fromMinor(known.sumOf { it.amountMinor }))
            if (known.size < entries.size) "≈ $sum" else sum
        }
        return NutritionFormatter.formatSlotSummary(total, cost)
    }

    private fun copyDay(records: List<MealRecordUiModel>, dateEpochMs: Long): CopyDayUiModel {
        val date = Instant.fromEpochMilliseconds(dateEpochMs).toLocalDateTime(timeZone).date
        val copied = records.filter { CopyDayToPlanRules.isCopyable(it.sourceType, it.sourceId) }
        val total = copied.fold(NutritionFacts.ZERO) { acc, record -> acc + record.nutrition }
        val prices = copied.mapNotNull { it.cost }
        val cost = prices.takeIf { it.isNotEmpty() }?.let { known ->
            val sum = MoneyFormatter.format(Money.fromMinor(known.sumOf { it.amountMinor }))
            if (known.size < copied.size) "≈ $sum" else sum
        }
        val skipped = records.size - copied.size
        return CopyDayUiModel(
            dateLabel = DateFormatter.formatDate(date),
            suggestedTitle = "План на ${DateFormatter.formatDayMonth(date)}",
            caloriesValue = NutritionFormatter.formatCaloriesNumber(total.calories),
            macrosLabel = "Б ${NutritionFormatter.formatGram(total.proteins)} · " +
                "Ж ${NutritionFormatter.formatGram(total.fats)} · У ${NutritionFormatter.formatGram(total.carbs)}",
            costLabel = cost,
            meals = MealType.entries.mapNotNull { type ->
                val slot = copied.filter { it.mealType == type }.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                CopyDayMealUiModel(
                    title = type.toMealName(),
                    countLabel = " · ${slot.size}",
                    caloriesLabel = NutritionFormatter.formatCalories(slot.sumOf { it.nutrition.calories }),
                    namesLabel = slot.joinToString(", ") { it.title },
                )
            },
            skippedLabel = skipped.takeIf { it > 0 }?.let { count ->
                val verb = if (count % 10 == 1 && count % 100 != 11) "не попадёт" else "не попадут"
                "${recordsWord(count)} без карточки $verb в план"
            },
        )
    }

    private fun recordsWord(count: Int): String {
        val word = when {
            count % 100 in 11..14 -> "записей"
            count % 10 == 1 -> "запись"
            count % 10 in 2..4 -> "записи"
            else -> "записей"
        }
        return "$count $word"
    }

    private fun MealType.toMealName(): String = when (this) {
        MealType.BREAKFAST -> "Завтрак"
        MealType.LUNCH -> "Обед"
        MealType.DINNER -> "Ужин"
        MealType.SNACK -> "Перекус"
    }

    private fun MealType.toSlotTitle(): String = when (this) {
        MealType.BREAKFAST -> "Утренний слот"
        MealType.LUNCH -> "Дневной приём"
        MealType.DINNER -> "Вечерний приём"
        MealType.SNACK -> "Перекус & Другое"
    }

    private fun calendar(calendar: DiaryState.PlanCalendar): PlanCalendarUiModel {
        val required = calendar.plan.datesNeeded
        val isRepeatable = calendar.plan.isRepeatable
        val isFull = !isRepeatable && calendar.selected.size >= required
        val days = DateFormatter.monthGrid(
            displayMonthAnchorEpochMs = calendar.monthEpochMs,
            selectedDateEpochMs = calendar.monthEpochMs,
            nowEpochMs = nowProvider(),
            timeZone = timeZone,
        ).map { day ->
            PlanCalendarDayUiModel(
                date = day.date,
                label = day.dayNumberLabel,
                isCurrentMonth = day.isCurrentMonth,
                isSelected = day.date in calendar.selected,
                isEnabled = day.date in calendar.selected || !isFull,
            )
        }
        val month = Instant.fromEpochMilliseconds(calendar.monthEpochMs).toLocalDateTime(timeZone).date
        return PlanCalendarUiModel(
            title = calendar.plan.title,
            counterLabel = if (isRepeatable) {
                "Выбрано дат: ${calendar.selected.size}"
            } else {
                "Выбрано дат: ${calendar.selected.size} из $required"
            },
            monthLabel = DateFormatter.formatMonthTitle(month),
            weeks = days.chunked(DAYS_IN_WEEK),
            canConfirm = if (isRepeatable) calendar.selected.isNotEmpty() else calendar.selected.size == required,
        )
    }
}
