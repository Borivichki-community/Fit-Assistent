package dev.andre.nutritionist.presentation.assignedplans

import dev.andre.nutritionist.domain.model.Entitlement
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate

/** Рационы тренера глазами клиента: предложения, принятые рационы и права доступа. */
data class AssignedPlansState(
    val userId: UserId = UserId(""),
    val today: LocalDate = LocalDate(1970, 1, 1),
    val assignments: List<PlanAssignment> = emptyList(),
    val entitlements: List<Entitlement> = emptyList(),
    val coachNames: Map<UserId, String> = emptyMap(),
    /** Выбранная клиентом дата старта предложения. */
    val startDates: Map<PlanAssignmentId, LocalDate> = emptyMap(),
    val selectedDays: Map<PlanAssignmentId, Int> = emptyMap(),
    val busy: Set<PlanAssignmentId> = emptySet(),
    val isRefreshing: Boolean = false,
    val refreshError: String? = null,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data object Loaded : Content
    }
}

sealed interface AssignedPlansEvent {
    sealed interface Ui : AssignedPlansEvent {
        data class Load(val userId: UserId) : Ui
        data object Refresh : Ui

        /** [utcDateMillis] — полночь выбранной даты по UTC, как отдаёт календарь. */
        data class StartDatePicked(val id: PlanAssignmentId, val utcDateMillis: Long) : Ui
        data class AcceptClicked(val id: PlanAssignmentId) : Ui
        data class DeclineClicked(val id: PlanAssignmentId) : Ui
        data class DaySelected(val id: PlanAssignmentId, val day: Int) : Ui
        data class ApplyClicked(val id: PlanAssignmentId) : Ui
    }

    sealed interface Internal : AssignedPlansEvent {
        data class Observed(val assignments: List<PlanAssignment>, val today: LocalDate) : Internal
        data class Refreshed(
            val entitlements: List<Entitlement>,
            val coachNames: Map<UserId, String>,
        ) : Internal
        data class RefreshFailed(val message: String) : Internal
        data class Answered(val id: PlanAssignmentId, val accepted: Boolean) : Internal
        data class Applied(val id: PlanAssignmentId, val day: Int, val dishes: Int) : Internal
        data class ActionFailed(val id: PlanAssignmentId, val message: String) : Internal
    }
}

sealed interface AssignedPlansCommand {
    data class Observe(val userId: UserId) : AssignedPlansCommand
    data class Refresh(val userId: UserId) : AssignedPlansCommand
    data class Answer(
        val userId: UserId,
        val id: PlanAssignmentId,
        val accept: Boolean,
        val startDate: LocalDate?,
    ) : AssignedPlansCommand
    data class Apply(val assignment: PlanAssignment, val date: LocalDate, val day: Int) : AssignedPlansCommand
}

sealed interface AssignedPlansNews {
    data class ShowSnackbar(val message: String) : AssignedPlansNews
}
