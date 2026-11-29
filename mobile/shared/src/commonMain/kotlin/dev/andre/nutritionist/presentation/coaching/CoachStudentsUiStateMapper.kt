package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.CoachLinkInitiator
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PlanAssignmentStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

class CoachStudentsUiStateMapper : UiStateMapper<CoachStudentsState, CoachStudentsUiState> {

    override fun map(state: CoachStudentsState): CoachStudentsUiState {
        val links = (state.content as? CoachStudentsState.Content.Loaded)?.links.orEmpty()
            .filter { it.status != CoachLinkStatus.REVOKED }
            .map { it.toUiModel(state) }
            // Сначала те, кто ждёт действия тренера.
            .sortedBy { it.state.ordinal }
        val query = state.searchQuery.trim()
        val content = when (val content = state.content) {
            CoachStudentsState.Content.Loading -> CoachStudentsUiState.Content.Loading
            is CoachStudentsState.Content.Loaded -> CoachStudentsUiState.Content.Success(
                links = links.filter {
                    it.matches(state.filter) &&
                        (it.studentLabel.contains(query, ignoreCase = true) || it.studentId.raw.contains(query, ignoreCase = true))
                },
            )
            is CoachStudentsState.Content.Error -> CoachStudentsUiState.Content.Error(content.message)
        }
        return CoachStudentsUiState(
            studentIdInput = state.studentIdInput,
            canViewDiary = state.canViewDiary,
            isInviting = state.isInviting,
            content = content,
            searchQuery = state.searchQuery,
            showInviteForm = state.showInviteForm,
            filter = state.filter,
            filters = CoachClientFilter.entries.map { filter ->
                CoachClientFilterUiModel(filter, links.count { it.matches(filter) }.toString())
            },
        )
    }

    private fun CoachStudentLink.toUiModel(state: CoachStudentsState): CoachStudentLinkUiModel {
        val overview = state.overview[studentId]
        val lastEntry = overview?.meals?.maxOfOrNull { it.date }
        val clientState = clientState(this, overview, lastEntry, state.today)
        val isActive = status == CoachLinkStatus.ACTIVE
        val canRead = isActive && canViewDiary
        return CoachStudentLinkUiModel(
            linkId = id,
            studentId = studentId,
            studentLabel = overview?.name ?: studentId.raw,
            avatar = overview?.avatar?.let { PhotoRef(PhotoKind.AVATAR, it) },
            state = clientState,
            statusLabel = statusLabel(clientState, lastEntry, state.today, canViewDiary),
            goalLabel = overview?.targets?.let { CoachNutritionFormatter.goal(it.goalType) },
            canOpenDiary = canRead,
            canAssign = isActive,
            isBusy = id in state.busyLinkIds,
            feedback = feedback.takeIf { isActive },
            day = overview?.meals?.takeIf { canRead }?.let { meals ->
                CoachNutritionFormatter.day(meals.filter { it.date == state.today }.map { it.record }, overview.targets)
            },
            feedbackEditor = state.feedback?.takeIf { it.linkId == id }?.let {
                val canEdit = it.status != CoachStudentsState.FeedbackStatus.Sending
                FeedbackEditorUiModel(
                    text = it.text,
                    canEdit = canEdit,
                    canSend = canEdit && it.text.isNotBlank(),
                    showRetry = it.status is CoachStudentsState.FeedbackStatus.Failed,
                )
            },
        )
    }

    private fun clientState(
        link: CoachStudentLink,
        overview: CoachClientOverview?,
        lastEntry: LocalDate?,
        today: LocalDate,
    ): CoachClientState {
        if (link.status == CoachLinkStatus.PENDING) {
            return if (link.initiator == CoachLinkInitiator.STUDENT) CoachClientState.REQUEST else CoachClientState.INVITED
        }
        if (link.status != CoachLinkStatus.ACTIVE) return CoachClientState.UNKNOWN
        val hasMenu = overview?.assignments?.any {
            it.status == PlanAssignmentStatus.PROPOSED || it.status == PlanAssignmentStatus.ACCEPTED
        }
        return when {
            hasMenu == false -> CoachClientState.AWAITING_MENU
            !link.canViewDiary -> CoachClientState.NO_ACCESS
            overview?.meals == null -> CoachClientState.UNKNOWN
            lastEntry != null && lastEntry.daysUntil(today) < OFFLINE_AFTER_DAYS -> CoachClientState.ONLINE
            else -> CoachClientState.OFFLINE
        }
    }

    private fun statusLabel(
        state: CoachClientState,
        lastEntry: LocalDate?,
        today: LocalDate,
        canViewDiary: Boolean,
    ): String = when (state) {
        CoachClientState.REQUEST ->
            if (canViewDiary) "Хочет к вам, дневник открыт" else "Хочет к вам, дневник закрыт"
        CoachClientState.INVITED -> "Приглашение отправлено"
        CoachClientState.NO_ACCESS -> "Дневник закрыт клиентом"
        CoachClientState.AWAITING_MENU -> "Ждёт меню"
        CoachClientState.ONLINE -> "На связи"
        CoachClientState.OFFLINE ->
            lastEntry?.let { "Без записей, дней: ${it.daysUntil(today)}" } ?: "Нет записей за неделю"
        CoachClientState.UNKNOWN -> "Данные не загрузились"
    }

    private fun CoachStudentLinkUiModel.matches(filter: CoachClientFilter): Boolean = when (filter) {
        CoachClientFilter.ALL -> true
        CoachClientFilter.NEEDS_ATTENTION -> state == CoachClientState.REQUEST ||
            state == CoachClientState.AWAITING_MENU || day?.isWarning == true
        CoachClientFilter.ACTIVE -> state == CoachClientState.ONLINE
        CoachClientFilter.OFFLINE -> state == CoachClientState.OFFLINE
    }

    private companion object {
        const val OFFLINE_AFTER_DAYS = 2
    }
}
