package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.PlanAssignmentStatus
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import dev.andre.nutritionist.presentation.dashboard.PlanCalendarDayUiModel
import dev.andre.nutritionist.presentation.dashboard.PlanCalendarUiModel
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter
import dev.andre.nutritionist.presentation.mappers.MealRecordUiMapper.toUiModel
import dev.andre.nutritionist.presentation.model.DayOfWeekUiModel
import dev.andre.nutritionist.presentation.model.MealRecordUiModel
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlin.math.roundToInt

data class ClientMealSlotUi(
    val type: MealType,
    val title: String,
    val subtitle: String,
    val statusLabel: String,
    val isFilled: Boolean,
    val entries: List<MealRecordUiModel>,
    /** Подсказка в пустом слоте. */
    val emptyHint: String,
)

data class ClientAssignmentUi(
    val id: PlanAssignmentId,
    val title: String,
    val statusLabel: String,
    val canCancel: Boolean,
)

data class AssignPlanOptionUi(
    val id: MealPlanTemplateId,
    val title: String,
    val subtitle: String,
    val isSelected: Boolean,
)

data class AccessTermUi(val days: Int?, val label: String, val isSelected: Boolean)

data class AssignModeUi(val placeOnDate: Boolean, val label: String, val hint: String, val isSelected: Boolean)

data class AssignSheetUi(
    val plans: List<AssignPlanOptionUi>,
    val kind: dev.andre.nutritionist.domain.model.PlanKind = dev.andre.nutritionist.domain.model.PlanKind.MEAL,
    val startDateLabel: String,
    val startDateUtcMillis: Long,
    val note: String,
    val accessTerms: List<AccessTermUi>,
    val canSend: Boolean,
    /** Как назначить: поставить на дату сразу или отправить клиенту на согласование. */
    val modes: List<AssignModeUi> = emptyList(),
    val sendLabel: String = "",
    /** Для плана на несколько дней даты можно выбрать по отдельности. */
    val canPickDates: Boolean = false,
    val calendar: PlanCalendarUiModel? = null,
)

data class TargetsEditorUi(
    val calories: String,
    val proteins: String,
    val fats: String,
    val carbs: String,
    val canEdit: Boolean,
    val error: String?,
)

data class ClientDiaryUiState(
    val title: String = "",
    val avatar: PhotoRef? = null,
    val content: Content = Content.Loading,
    val assignSheet: AssignSheetUi? = null,
    val note: FeedbackEditorUiModel? = null,
    val targetsEditor: TargetsEditorUi? = null,
    /** Тренер может менять нормы: связь действует и нормы клиента известны. */
    val canEditTargets: Boolean = false,
) {
    sealed interface Content {
        data object Loading : Content
        data class Error(val message: String) : Content
        data class Success(
            val goalLabel: String?,
            val planLabel: String,
            val feedback: String?,
            val monthLabel: String,
            val weekLabel: String,
            val weekDays: List<DayOfWeekUiModel>,
            val loggedDates: Set<LocalDate>,
            val selectedDateEpochMs: Long,
            /** null, когда дневник ещё грузится или недоступен. */
            val day: CoachClientDayUi?,
            val diaryNotice: String?,
            val remainingLabel: String?,
            val slots: List<ClientMealSlotUi>,
            val assignments: List<ClientAssignmentUi>,
            val canApprove: Boolean,
            /** Замечание тренера к выбранному дню. */
            val dayNote: String? = null,
            val isDayApproved: Boolean = false,
            /** Тренировки выбранного дня клиента; null — дневник недоступен. */
            val workouts: List<ClientWorkoutUi>? = null,
        ) : Content
    }
}

/** Упражнение клиента за день: «4 подх. · до 62,5 кг · 8 мин». */
data class ClientWorkoutUi(
    val id: dev.andre.nutritionist.domain.model.ExerciseRecordId,
    val title: String,
    val subtitle: String,
)

class ClientDiaryUiStateMapper(
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : UiStateMapper<ClientDiaryState, ClientDiaryUiState> {

    override fun map(state: ClientDiaryState): ClientDiaryUiState {
        val overview = state.client.overview
        return ClientDiaryUiState(
            title = overview.name ?: state.studentId.raw,
            avatar = overview.avatar?.let { PhotoRef(PhotoKind.AVATAR, it) },
            content = when (val content = state.content) {
                ClientDiaryState.Content.Loading -> ClientDiaryUiState.Content.Loading
                is ClientDiaryState.Content.Error -> ClientDiaryUiState.Content.Error(content.message)
                ClientDiaryState.Content.Loaded -> success(state)
            },
            assignSheet = state.assignSheet?.let { sheet(state, it) },
            canEditTargets = state.client.link?.status == CoachLinkStatus.ACTIVE && overview.targets != null,
            targetsEditor = state.targetsEditor?.let {
                TargetsEditorUi(it.calories, it.proteins, it.fats, it.carbs, canEdit = !it.isSaving, error = it.error)
            },
            note = state.note?.let {
                FeedbackEditorUiModel(
                    text = it.text,
                    canEdit = !it.isSending,
                    canSend = !it.isSending && it.text.isNotBlank(),
                    showRetry = !it.isSending && it.key != null,
                )
            },
        )
    }

    private fun success(state: ClientDiaryState): ClientDiaryUiState.Content.Success {
        val zone = timeZone()
        val week = state.week
        val loaded = (week as? ClientDiaryState.WeekDiary.Loaded)?.meals
        val loggedDates = loaded.orEmpty().mapTo(HashSet()) { it.date }
        val dayRecords = state.dayMeals().map { it.record }.sortedBy { it.recordedAt }
        val targets = state.client.overview.targets
        val selectedMs = noon(state.selectedDate, zone)
        val remaining = targets?.calories?.takeIf { it > 0 && loaded != null }
            ?.let { it - dayRecords.sumOf { record -> record.nutrition.calories }.roundToInt() }
        return ClientDiaryUiState.Content.Success(
            goalLabel = targets?.let { CoachNutritionFormatter.goal(it.goalType) },
            planLabel = planLabel(state),
            feedback = state.client.link?.feedback,
            monthLabel = DateFormatter.formatMonthYear(selectedMs, zone),
            weekLabel = DateFormatter.formatMonthWeekLabel(selectedMs, zone),
            weekDays = DateFormatter.weekDaysForDate(
                selectedDateEpochMs = selectedMs,
                nowEpochMs = noon(state.today, zone),
                datesWithMeals = loggedDates,
                timeZone = zone,
            ),
            loggedDates = loggedDates,
            selectedDateEpochMs = selectedMs,
            day = loaded?.let { CoachNutritionFormatter.day(dayRecords, targets) },
            diaryNotice = (week as? ClientDiaryState.WeekDiary.Unavailable)?.reason,
            remainingLabel = remaining?.let {
                if (it >= 0) "Осталось: ${calories(it)}" else "Сверх нормы: ${calories(-it)}"
            },
            workouts = (week as? ClientDiaryState.WeekDiary.Loaded)?.workouts?.filter { it.day == state.selectedDate }?.map { record ->
                val heaviest = record.sets.maxOfOrNull { it.weightKg } ?: 0.0
                ClientWorkoutUi(
                    id = record.id,
                    title = record.name,
                    subtitle = listOfNotNull(
                        record.sets.takeIf { it.isNotEmpty() }?.let { "${it.size} подх." },
                        heaviest.takeIf { it > 0.0 }?.let { "до ${dev.andre.nutritionist.presentation.exercises.ExerciseLabels.weight(it)}" },
                        "${record.minutes} мин",
                        record.caloriesBurned.takeIf { it > 0 }?.let { "$it ккал" },
                    ).joinToString(" · "),
                )
            },
            slots = if (loaded == null) {
                emptyList()
            } else {
                MealType.entries.map { type ->
                    val records = dayRecords.filter { it.mealType == type }
                    val entries = records.map { it.toUiModel(targets?.calories ?: 0, zone) }
                    val total = records.sumOf { it.nutrition.calories }.roundToInt()
                    ClientMealSlotUi(
                        type = type,
                        title = slotTitle(type),
                        subtitle = entries.firstOrNull()?.let { "Первая запись в ${it.timeLabel}" } ?: "Записей нет",
                        statusLabel = if (records.isEmpty()) {
                            "Не заполнено"
                        } else {
                            "Блюд: ${records.size} · ${calories(total)}"
                        },
                        isFilled = records.isNotEmpty(),
                        entries = entries,
                        emptyHint = "Клиент ещё не записал этот приём пищи",
                    )
                }
            },
            assignments = state.client.overview.assignments.orEmpty().map(::assignment),
            canApprove = dayRecords.isNotEmpty() && !state.isApproving &&
                state.dayNotes[state.selectedDate]?.approved != true,
            dayNote = state.dayNotes[state.selectedDate]?.comment?.takeIf { it.isNotBlank() },
            isDayApproved = state.dayNotes[state.selectedDate]?.approved == true,
        )
    }

    /** Принятый план, действующий в выбранный день, иначе состояние назначений. */
    private fun planLabel(state: ClientDiaryState): String {
        val assignments = state.client.overview.assignments ?: return "Планы не загрузились"
        val current = assignments
            .filter { it.status == PlanAssignmentStatus.ACCEPTED }
            .firstNotNullOfOrNull { assignment ->
                assignment.dayNumberOn(state.selectedDate)?.let { assignment to it }
            }
        return when {
            current != null ->
                "${current.first.plan.title} · день ${current.second} из ${current.first.plan.durationDays}"
            assignments.any { it.status == PlanAssignmentStatus.PROPOSED } -> "План ждёт ответа клиента"
            else -> "План на этот день не назначен"
        }
    }

    private fun assignment(assignment: PlanAssignment): ClientAssignmentUi {
        val startDate = assignment.startDate
        val start = startDate?.let { DateFormatter.formatDayMonth(it) }
        // Дни, выбранные в календаре, перечисляются вместо одной даты старта.
        val days = startDate?.takeIf { assignment.dayOffsets.isNotEmpty() }?.let { first ->
            DateFormatter.formatDayList((1..assignment.plan.durationDays).map { assignment.dateOfDay(first, it) })
        }?.let { ", дни: $it" }
        return ClientAssignmentUi(
            id = assignment.id,
            title = assignment.plan.title,
            statusLabel = when (assignment.status) {
                PlanAssignmentStatus.PROPOSED ->
                    "Предложен" + (days ?: start?.let { ", старт с $it" }.orEmpty())
                PlanAssignmentStatus.ACCEPTED -> "Принят" + (days ?: start?.let { ", старт $it" }.orEmpty())
                PlanAssignmentStatus.DECLINED -> "Отклонён клиентом"
                PlanAssignmentStatus.CANCELLED -> "Отозван"
            },
            canCancel = assignment.status == PlanAssignmentStatus.PROPOSED,
        )
    }

    private fun sheet(state: ClientDiaryState, sheet: ClientDiaryState.AssignSheet) = AssignSheetUi(
        // Сначала планы самого клиента, потом общие.
        kind = sheet.kind,
        plans = state.client.plans.filter { it.kind == sheet.kind }.sortedBy { it.clientId == null }.map { plan ->
            val daily = plan.avgDailyNutrition.calories
            AssignPlanOptionUi(
                id = plan.id,
                title = plan.title,
                subtitle = (if (plan.clientId == null) "Общий, клиенту достанется копия · " else "План клиента · ") +
                    "Дней: ${plan.durationDays}" +
                    if (daily > 0.0) " · ≈ ${NutritionFormatter.formatCaloriesNumber(daily)} ккал в день" else "",
                isSelected = plan.id == sheet.selectedPlanId,
            )
        },
        startDateLabel = if (sheet.dates.isEmpty()) {
            "Старт: ${DateFormatter.formatDayMonth(sheet.startDate)}"
        } else {
            "Дни: ${DateFormatter.formatDayList(sheet.dates)}"
        },
        startDateUtcMillis = sheet.startDate.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
        note = sheet.note,
        accessTerms = listOf(null, MONTH_DAYS, QUARTER_DAYS).map { days ->
            AccessTermUi(days, days?.let { "$it дней" } ?: "Без срока", days == sheet.accessDays)
        },
        canSend = sheet.selectedPlanId != null && !sheet.isSending,
        modes = listOf(
            AssignModeUi(
                placeOnDate = false,
                label = "На согласование",
                hint = "Клиент получит предложение и сам примет план",
                isSelected = !sheet.placeOnDate,
            ),
            AssignModeUi(
                placeOnDate = true,
                label = "Поставить на дату",
                hint = "План сразу появится у клиента с выбранной даты",
                isSelected = sheet.placeOnDate,
            ),
        ),
        sendLabel = if (sheet.placeOnDate) "Поставить план" else "Отправить на согласование",
        canPickDates = state.planDays(sheet.selectedPlanId) > 1,
        calendar = sheet.calendar?.let { calendar(state, sheet.selectedPlanId, it) },
    )

    private fun calendar(
        state: ClientDiaryState,
        planId: MealPlanTemplateId?,
        choice: ClientDiaryState.DateChoice,
    ): PlanCalendarUiModel {
        val zone = timeZone()
        val required = state.planDays(planId)
        val isFull = choice.selected.size >= required
        val month = noon(choice.month, zone)
        val days = DateFormatter.monthGrid(
            displayMonthAnchorEpochMs = month,
            selectedDateEpochMs = month,
            nowEpochMs = noon(state.today, zone),
            timeZone = zone,
        ).map { day ->
            PlanCalendarDayUiModel(
                date = day.date,
                label = day.dayNumberLabel,
                isCurrentMonth = day.isCurrentMonth,
                isSelected = day.date in choice.selected,
                isEnabled = day.date in choice.selected || (!isFull && day.date >= state.today),
            )
        }
        return PlanCalendarUiModel(
            title = state.client.plans.firstOrNull { it.id == planId }?.title.orEmpty(),
            counterLabel = "Выбрано дат: ${choice.selected.size} из $required",
            monthLabel = DateFormatter.formatMonthTitle(choice.month),
            weeks = days.chunked(DAYS_IN_WEEK),
            canConfirm = required > 0 && choice.selected.size == required,
        )
    }

    private fun slotTitle(type: MealType): String = when (type) {
        MealType.BREAKFAST -> "Завтрак"
        MealType.LUNCH -> "Обед"
        MealType.DINNER -> "Ужин"
        MealType.SNACK -> "Перекус и другое"
    }

    private fun calories(value: Int): String = "${NutritionFormatter.formatCaloriesNumber(value.toDouble())} ккал"

    private fun noon(date: LocalDate, zone: TimeZone): Long =
        LocalDateTime(date, LocalTime(NOON_HOUR, 0)).toInstant(zone).toEpochMilliseconds()

    private companion object {
        const val NOON_HOUR = 12
        const val DAYS_IN_WEEK = 7
        const val MONTH_DAYS = 30
        const val QUARTER_DAYS = 90
    }
}
