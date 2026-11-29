package dev.andre.nutritionist.presentation.assignedplans

import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.PlanAssignmentStatus
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

class AssignedPlansUpdate :
    DslUpdate<AssignedPlansState, AssignedPlansEvent, AssignedPlansCommand, AssignedPlansNews>() {

    override fun NextBuilder<AssignedPlansState, AssignedPlansCommand, AssignedPlansNews>.update(
        event: AssignedPlansEvent,
    ) {
        when (event) {
            is AssignedPlansEvent.Ui.Load -> {
                val isSameUser = state.userId == event.userId
                state {
                    if (isSameUser) {
                        copy(isRefreshing = true)
                    } else {
                        AssignedPlansState(userId = event.userId, isRefreshing = true)
                    }
                }
                if (isSameUser) {
                    commands(AssignedPlansCommand.Refresh(event.userId))
                } else {
                    commands(AssignedPlansCommand.Observe(event.userId), AssignedPlansCommand.Refresh(event.userId))
                }
            }

            AssignedPlansEvent.Ui.Refresh -> {
                if (state.isRefreshing) return
                state { copy(isRefreshing = true) }
                commands(AssignedPlansCommand.Refresh(state.userId))
            }

            is AssignedPlansEvent.Ui.StartDatePicked -> {
                val date = Instant.fromEpochMilliseconds(event.utcDateMillis).toLocalDateTime(TimeZone.UTC).date
                if (date < state.today) {
                    news(AssignedPlansNews.ShowSnackbar("Дата старта не может быть в прошлом"))
                    return
                }
                state { copy(startDates = startDates + (event.id to date)) }
            }

            is AssignedPlansEvent.Ui.AcceptClicked -> answer(event.id, accept = true)

            is AssignedPlansEvent.Ui.DeclineClicked -> answer(event.id, accept = false)

            is AssignedPlansEvent.Ui.DaySelected -> {
                state { copy(selectedDays = selectedDays + (event.id to event.day)) }
            }

            is AssignedPlansEvent.Ui.ApplyClicked -> {
                val assignment = state.find(event.id) ?: return
                if (event.id in state.busy) return
                val start = assignment.startDate ?: return
                val day = state.selectedDay(assignment)
                if (day in assignment.appliedDays) {
                    news(AssignedPlansNews.ShowSnackbar("Этот день уже добавлен в дневник"))
                    return
                }
                state { copy(busy = busy + event.id) }
                commands(AssignedPlansCommand.Apply(assignment, state.dateOfDay(start, day), day))
            }

            is AssignedPlansEvent.Internal.Observed -> state {
                copy(assignments = event.assignments, today = event.today, content = AssignedPlansState.Content.Loaded)
            }

            is AssignedPlansEvent.Internal.Refreshed -> state {
                copy(
                    entitlements = event.entitlements,
                    coachNames = coachNames + event.coachNames,
                    isRefreshing = false,
                    refreshError = null,
                )
            }

            is AssignedPlansEvent.Internal.RefreshFailed -> state {
                copy(isRefreshing = false, refreshError = event.message)
            }

            is AssignedPlansEvent.Internal.Answered -> {
                state { copy(busy = busy - event.id) }
                news(
                    AssignedPlansNews.ShowSnackbar(
                        if (event.accepted) "Рацион принят: он доступен и без сети" else "Предложение отклонено",
                    ),
                )
                commands(AssignedPlansCommand.Refresh(state.userId))
            }

            is AssignedPlansEvent.Internal.Applied -> {
                // Выбор не сбрасываем: клиент должен увидеть отметку именно на добавленном дне.
                state { copy(busy = busy - event.id) }
                news(AssignedPlansNews.ShowSnackbar("День ${event.day} добавлен в дневник, блюд: ${event.dishes}"))
            }

            is AssignedPlansEvent.Internal.ActionFailed -> {
                state { copy(busy = busy - event.id) }
                news(AssignedPlansNews.ShowSnackbar(event.message))
            }
        }
    }

    private fun NextBuilder<AssignedPlansState, AssignedPlansCommand, AssignedPlansNews>.answer(
        id: PlanAssignmentId,
        accept: Boolean,
    ) {
        val assignment = state.find(id) ?: return
        if (assignment.status != PlanAssignmentStatus.PROPOSED || id in state.busy) return
        state { copy(busy = busy + id) }
        val startDate = if (accept) state.startDateOf(assignment) else null
        commands(AssignedPlansCommand.Answer(state.userId, id, accept, startDate))
    }

    private fun AssignedPlansState.find(id: PlanAssignmentId): PlanAssignment? = assignments.firstOrNull { it.id == id }

    private fun AssignedPlansState.dateOfDay(start: LocalDate, day: Int): LocalDate =
        DateFormatter.addDays(start, day - 1)
}

/** Дата старта предложения: выбранная клиентом, иначе пожелание тренера, но не раньше сегодняшнего дня. */
internal fun AssignedPlansState.startDateOf(assignment: PlanAssignment): LocalDate =
    startDates[assignment.id] ?: assignment.startDate?.takeIf { it >= today } ?: today

/** Выбранный день рациона: по умолчанию сегодняшний, иначе первый ещё не добавленный. */
internal fun AssignedPlansState.selectedDay(assignment: PlanAssignment): Int =
    selectedDays[assignment.id]
        ?: assignment.dayNumberOn(today)
        ?: (1..assignment.plan.durationDays).firstOrNull { it !in assignment.appliedDays }
        ?: 1
