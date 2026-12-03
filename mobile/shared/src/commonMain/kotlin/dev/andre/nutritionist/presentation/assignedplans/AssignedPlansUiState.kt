package dev.andre.nutritionist.presentation.assignedplans

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.Entitlement
import dev.andre.nutritionist.domain.model.GrantSource
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.PlanAssignmentStatus
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

data class AssignedPlansUiState(
    val isRefreshing: Boolean = false,
    val banner: String? = null,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data class Success(
            val proposals: List<PlanProposalUi>,
            val accepted: List<AcceptedPlanUi>,
            val entitlements: List<EntitlementUi>,
        ) : Content {
            val isEmpty: Boolean get() = proposals.isEmpty() && accepted.isEmpty() && entitlements.isEmpty()
        }
    }
}

data class PlanProposalUi(
    val id: PlanAssignmentId,
    val title: String,
    val coachLabel: String,
    val summaryLabel: String,
    val note: String,
    val dishes: List<String>,
    /** То же по дням: показывается, когда план развернули. */
    val days: List<ProposalDayUi>,
    val startDateLabel: String,
    val startDateUtcMillis: Long,
    val isBusy: Boolean,
    /** Даты дней плана, если тренер выбрал их в календаре; при другом старте они сдвигаются вместе. */
    val datesLabel: String? = null,
)

data class ProposalDayUi(
    val title: String,
    val dishes: List<String>,
)

data class PlanDayChipUi(
    val number: Int,
    val label: String,
    val isSelected: Boolean,
    val isApplied: Boolean,
)

data class AcceptedPlanUi(
    val id: PlanAssignmentId,
    val title: String,
    val coachLabel: String,
    val summaryLabel: String,
    val accessLabel: String,
    val days: List<PlanDayChipUi>,
    val dishes: List<String>,
    val applyLabel: String,
    val canApply: Boolean,
)

data class EntitlementUi(
    val key: String,
    val title: String,
    val sourceLabel: String,
    val termLabel: String,
    val isActive: Boolean,
)

class AssignedPlansUiStateMapper(
    private val now: () -> Instant = { Clock.System.now() },
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : UiStateMapper<AssignedPlansState, AssignedPlansUiState> {

    override fun map(state: AssignedPlansState): AssignedPlansUiState {
        val content = when (state.content) {
            AssignedPlansState.Content.Loading -> AssignedPlansUiState.Content.Loading
            AssignedPlansState.Content.Loaded -> AssignedPlansUiState.Content.Success(
                proposals = state.assignments
                    .filter { it.status == PlanAssignmentStatus.PROPOSED }
                    .map { proposal(state, it) },
                accepted = state.assignments
                    .filter { it.status == PlanAssignmentStatus.ACCEPTED }
                    .map { accepted(state, it) },
                entitlements = state.entitlements.map(::entitlement),
            )
        }
        return AssignedPlansUiState(
            isRefreshing = state.isRefreshing,
            banner = state.refreshError,
            content = content,
        )
    }

    private fun proposal(state: AssignedPlansState, assignment: PlanAssignment): PlanProposalUi {
        val start = state.startDateOf(assignment)
        return PlanProposalUi(
            id = assignment.id,
            title = assignment.plan.title,
            coachLabel = coachLabel(state, assignment.coachId),
            summaryLabel = summary(assignment),
            note = assignment.note,
            dishes = assignment.plan.days.flatMap { day ->
                day.items.map { "День ${day.dayNumber}: ${it.nameSnapshot}" }
            },
            days = (1..assignment.plan.durationDays).map { number -> proposalDay(assignment, number) },
            startDateLabel = "Старт: ${DateFormatter.formatDayMonth(start)}",
            startDateUtcMillis = start.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
            isBusy = assignment.id in state.busy,
            datesLabel = assignment.dayOffsets.takeIf { it.isNotEmpty() }?.let {
                val dates = (1..assignment.plan.durationDays).map { number -> assignment.dateOfDay(start, number) }
                "Дни плана: ${DateFormatter.formatDayList(dates)}"
            },
        )
    }

    private fun proposalDay(assignment: PlanAssignment, number: Int): ProposalDayUi {
        val items = assignment.plan.days.firstOrNull { it.dayNumber == number }?.items.orEmpty()
        val calories = items.sumOf { it.nutrition.calories }
        return ProposalDayUi(
            title = if (items.isEmpty()) {
                "День $number · блюд нет"
            } else {
                "День $number · ${NutritionFormatter.formatCaloriesNumber(calories)} ккал"
            },
            dishes = items.sortedBy { it.mealSlot.ordinal }.map { item ->
                "${item.mealSlot.toRussianTitle()}: ${item.nameSnapshot} · " +
                    "${item.weightGrams.toInt()} г · " +
                    "${NutritionFormatter.formatCaloriesNumber(item.nutrition.calories)} ккал"
            },
        )
    }

    private fun MealType.toRussianTitle(): String = when (this) {
        MealType.BREAKFAST -> "Завтрак"
        MealType.LUNCH -> "Обед"
        MealType.DINNER -> "Ужин"
        MealType.SNACK -> "Перекус"
    }

    private fun accepted(state: AssignedPlansState, assignment: PlanAssignment): AcceptedPlanUi {
        val start = assignment.startDate ?: state.today
        val selected = state.selectedDay(assignment)
        val selectedDate = assignment.dateOfDay(start, selected)
        val isUsable = assignment.isUsable(now())
        val isApplied = selected in assignment.appliedDays
        val dishes = assignment.plan.days.firstOrNull { it.dayNumber == selected }?.items.orEmpty()
        return AcceptedPlanUi(
            id = assignment.id,
            title = assignment.plan.title,
            coachLabel = coachLabel(state, assignment.coachId),
            summaryLabel = "Старт ${DateFormatter.formatDayMonth(start)} · ${summary(assignment)}",
            accessLabel = accessLabel(assignment, isUsable),
            days = (1..assignment.plan.durationDays).map { number ->
                PlanDayChipUi(
                    number = number,
                    label = DateFormatter.formatDayMonthShort(assignment.dateOfDay(start, number)),
                    isSelected = number == selected,
                    isApplied = number in assignment.appliedDays,
                )
            },
            dishes = dishes.map {
                "${it.nameSnapshot} · ${NutritionFormatter.formatCaloriesNumber(it.nutrition.calories)} ккал"
            },
            applyLabel = when {
                isApplied -> "День $selected уже в дневнике"
                dishes.isEmpty() -> "В этот день блюд нет"
                else -> "Добавить в дневник на ${DateFormatter.formatDayMonth(selectedDate)}"
            },
            canApply = isUsable && !isApplied && dishes.isNotEmpty() && assignment.id !in state.busy,
        )
    }

    private fun entitlement(entitlement: Entitlement): EntitlementUi {
        val expiresAt = entitlement.grant.expiresAt
        val until = expiresAt?.let { DateFormatter.formatDayMonth(it.toLocalDateTime(timeZone()).date) }
        return EntitlementUi(
            key = entitlement.grant.id.raw,
            title = entitlement.title.ifBlank { "Материал тренера" },
            sourceLabel = when (entitlement.grant.grantSource) {
                GrantSource.COACH_GRANT -> "Выдан тренером"
                GrantSource.PURCHASE -> "Куплен"
                GrantSource.SUBSCRIPTION -> "По подписке"
                GrantSource.UNSPECIFIED -> "Доступ"
            },
            termLabel = when {
                until == null -> "Без срока"
                entitlement.isActive -> "Действует до $until"
                else -> "Истёк $until"
            },
            isActive = entitlement.isActive,
        )
    }

    private fun accessLabel(assignment: PlanAssignment, isUsable: Boolean): String {
        val until = assignment.accessExpiresAt
            ?.let { DateFormatter.formatDayMonth(it.toLocalDateTime(timeZone()).date) }
        return when {
            !isUsable -> "Доступ закрыт"
            until != null -> "Доступ до $until"
            else -> "Доступен без сети"
        }
    }

    // Без сети имя тренера неизвестно: обрывок идентификатора клиенту ничего не говорит.
    private fun coachLabel(state: AssignedPlansState, coachId: UserId): String =
        state.coachNames[coachId]?.let { "Тренер: $it" } ?: "От тренера"

    private fun summary(assignment: PlanAssignment): String {
        val days = assignment.plan.durationDays
        val calories = assignment.plan.avgDailyNutrition.calories
        val daily = if (calories > 0.0) " · ≈ ${NutritionFormatter.formatCaloriesNumber(calories)} ккал в день" else ""
        return "Дней: $days$daily"
    }
}
