package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.PeopleQuery
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter

class CoachStudentsUpdate : DslUpdate<CoachStudentsState, CoachStudentsEvent, CoachStudentsCommand, CoachStudentsNews>() {

    override fun NextBuilder<CoachStudentsState, CoachStudentsCommand, CoachStudentsNews>.update(
        event: CoachStudentsEvent,
    ) {
        when (event) {
            is CoachStudentsEvent.Ui.Load -> {
                state { copy(currentUserId = event.coachUserId, content = CoachStudentsState.Content.Loading) }
                commands(CoachStudentsCommand.LoadLinks(event.coachUserId))
            }

            CoachStudentsEvent.Ui.Retry -> {
                if (state.currentUserId.raw.isNotBlank()) {
                    state { copy(content = CoachStudentsState.Content.Loading) }
                    commands(CoachStudentsCommand.LoadLinks(state.currentUserId))
                }
            }

            is CoachStudentsEvent.Ui.StudentIdChanged -> {
                state { copy(studentIdInput = event.value, found = emptyList()) }
            }

            is CoachStudentsEvent.Ui.SearchChanged -> state { copy(searchQuery = event.value) }

            is CoachStudentsEvent.Ui.FilterSelected -> state { copy(filter = event.filter) }

            CoachStudentsEvent.Ui.InviteFormToggled -> state { copy(showInviteForm = !showInviteForm) }

            is CoachStudentsEvent.Ui.OpenFeedback -> {
                if (state.feedback?.status == CoachStudentsState.FeedbackStatus.Sending) return
                if (state.links.none { it.id == event.linkId && it.status == CoachLinkStatus.ACTIVE }) return
                state { copy(feedback = CoachStudentsState.FeedbackEditor(event.linkId)) }
            }

            is CoachStudentsEvent.Ui.FeedbackChanged -> {
                val editor = state.feedback ?: return
                if (editor.status == CoachStudentsState.FeedbackStatus.Sending) return
                state { copy(feedback = editor.copy(text = event.text.take(1000), status = CoachStudentsState.FeedbackStatus.Draft)) }
            }

            CoachStudentsEvent.Ui.CloseFeedback -> {
                if (state.feedback?.status != CoachStudentsState.FeedbackStatus.Sending) state { copy(feedback = null) }
            }

            CoachStudentsEvent.Ui.SendFeedback -> {
                val editor = state.feedback ?: return
                if (editor.text.isBlank() || editor.status == CoachStudentsState.FeedbackStatus.Sending) return
                val key = (editor.status as? CoachStudentsState.FeedbackStatus.Failed)?.key
                state { copy(feedback = editor.copy(status = CoachStudentsState.FeedbackStatus.Sending)) }
                commands(CoachStudentsCommand.PublishFeedback(editor.linkId, editor.text.trim(), key))
            }

            is CoachStudentsEvent.Internal.FeedbackPublished -> state {
                val updated = links.map { if (it.id == event.linkId) it.copy(feedback = event.text) else it }
                copy(feedback = null, links = updated, content = CoachStudentsState.Content.Loaded(updated))
            }

            is CoachStudentsEvent.Internal.FeedbackFailed -> {
                val editor = state.feedback ?: return
                state { copy(feedback = editor.copy(status = CoachStudentsState.FeedbackStatus.Failed(event.key))) }
            }

            is CoachStudentsEvent.Ui.CanViewDiaryChanged -> {
                state { copy(canViewDiary = event.enabled) }
            }

            CoachStudentsEvent.Ui.InviteClicked -> {
                val target = state.studentIdInput.trim()
                if (target.isEmpty()) {
                    news(CoachStudentsNews.ShowSnackbar("Введите имя пользователя, почту или ID клиента"))
                    return
                }
                if (state.isInviting) return
                state { copy(isInviting = true, found = emptyList()) }
                commands(
                    if (PeopleQuery.isSearch(target)) {
                        CoachStudentsCommand.SearchPeople(target)
                    } else {
                        CoachStudentsCommand.InviteStudent(
                            coachUserId = state.currentUserId,
                            studentId = UserId(target),
                            canViewDiary = state.canViewDiary,
                        )
                    },
                )
            }

            is CoachStudentsEvent.Ui.PersonPicked -> {
                if (state.isInviting) return
                state { copy(isInviting = true, found = emptyList()) }
                commands(
                    CoachStudentsCommand.InviteStudent(
                        coachUserId = state.currentUserId,
                        studentId = event.userId,
                        canViewDiary = state.canViewDiary,
                    ),
                )
            }

            is CoachStudentsEvent.Internal.PeopleFound -> {
                state { copy(isInviting = false, found = event.people) }
                if (event.people.isEmpty()) {
                    news(CoachStudentsNews.ShowSnackbar("Никого не нашли. Проверьте имя пользователя или почту"))
                }
            }

            is CoachStudentsEvent.Ui.OpenDiaryClicked -> {
                news(CoachStudentsNews.NavigateToStudentMenu(event.studentId))
            }

            is CoachStudentsEvent.Ui.AssignMenuClicked -> {
                news(CoachStudentsNews.NavigateToStudentMenu(event.studentId, openAssign = true))
            }

            is CoachStudentsEvent.Ui.AnswerRequestClicked ->
                change(event.linkId, CoachStudentsCommand.RespondRequest(event.linkId, event.accept))

            is CoachStudentsEvent.Ui.EndLinkClicked ->
                change(
                    event.linkId,
                    CoachStudentsCommand.EndLink(
                        event.linkId,
                        releaseTargetsOf = state.links
                            .firstOrNull { it.id == event.linkId && it.status == CoachLinkStatus.ACTIVE }?.studentId,
                    ),
                )

            is CoachStudentsEvent.Internal.LinkChanged -> {
                val updated = state.links.map { if (it.id == event.link.id) event.link else it }
                state {
                    copy(
                        busyLinkIds = busyLinkIds - event.link.id,
                        links = updated,
                        content = CoachStudentsState.Content.Loaded(updated),
                    )
                }
                // Данные нового клиента (дневник, нормы) появляются только после перезагрузки.
                commands(CoachStudentsCommand.LoadLinks(state.currentUserId))
            }

            is CoachStudentsEvent.Internal.LinkFailed -> {
                state { copy(busyLinkIds = busyLinkIds - event.linkId) }
                news(CoachStudentsNews.ShowSnackbar("Не удалось изменить связь: проверьте сеть и обновите список"))
            }

            CoachStudentsEvent.Ui.OpenMealPlansClicked -> {
                news(CoachStudentsNews.NavigateToMealPlans)
            }

            is CoachStudentsEvent.Internal.LinksLoaded -> {
                state {
                    copy(
                        links = event.links,
                        overview = event.overview,
                        today = event.today,
                        content = CoachStudentsState.Content.Loaded(event.links),
                    )
                }
            }

            is CoachStudentsEvent.Internal.LinksFailed -> {
                state {
                    copy(
                        content = CoachStudentsState.Content.Error(
                            ErrorMessageFormatter.format(event.error, "Не удалось загрузить список учеников"),
                        ),
                    )
                }
            }

            is CoachStudentsEvent.Internal.StudentInvited -> {
                val updated = listOf(event.link) + state.links.filterNot { it.id == event.link.id }
                state {
                    copy(
                        studentIdInput = "",
                        showInviteForm = false,
                        isInviting = false,
                        links = updated,
                        content = CoachStudentsState.Content.Loaded(updated),
                    )
                }
                news(CoachStudentsNews.ShowSnackbar("Приглашение отправлено: ${event.link.studentId.raw}"))
            }

            is CoachStudentsEvent.Internal.InviteFailed -> {
                state { copy(isInviting = false) }
                news(
                    CoachStudentsNews.ShowSnackbar(
                        ErrorMessageFormatter.format(event.error, "Не удалось отправить приглашение"),
                    ),
                )
            }
        }
    }

    private fun NextBuilder<CoachStudentsState, CoachStudentsCommand, CoachStudentsNews>.change(
        linkId: CoachLinkId,
        command: CoachStudentsCommand,
    ) {
        if (linkId in state.busyLinkIds) return
        state { copy(busyLinkIds = busyLinkIds + linkId) }
        commands(command)
    }
}
