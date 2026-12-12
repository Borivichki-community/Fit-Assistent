package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkInitiator
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.PeopleQuery
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter

class StudentCoachingUpdate : DslUpdate<StudentCoachingState, StudentCoachingEvent, StudentCoachingCommand, StudentCoachingNews>() {

    override fun NextBuilder<StudentCoachingState, StudentCoachingCommand, StudentCoachingNews>.update(
        event: StudentCoachingEvent,
    ) {
        when (event) {
            is StudentCoachingEvent.Ui.Load -> {
                state { copy(currentUserId = event.studentUserId, content = StudentCoachingState.Content.Loading) }
                commands(StudentCoachingCommand.LoadData(event.studentUserId))
            }

            StudentCoachingEvent.Ui.Retry -> {
                state { copy(content = StudentCoachingState.Content.Loading) }
                commands(StudentCoachingCommand.LoadData(state.currentUserId))
            }

            is StudentCoachingEvent.Ui.CoachIdChanged ->
                state { copy(coachIdInput = event.value, found = emptyList()) }

            is StudentCoachingEvent.Ui.PersonPicked -> {
                if (state.isRequesting) return
                state { copy(isRequesting = true, found = emptyList()) }
                commands(StudentCoachingCommand.RequestCoach(event.userId, state.requestCanViewDiary))
            }

            is StudentCoachingEvent.Internal.PeopleFound -> {
                state { copy(isRequesting = false, found = event.people) }
                if (event.people.isEmpty()) {
                    news(StudentCoachingNews.ShowSnackbar("Никого не нашли. Проверьте имя пользователя или почту"))
                }
            }

            is StudentCoachingEvent.Internal.SearchFailed -> {
                state { copy(isRequesting = false) }
                news(
                    StudentCoachingNews.ShowSnackbar(
                        ErrorMessageFormatter.format(event.error, "Не удалось найти тренера"),
                    ),
                )
            }

            is StudentCoachingEvent.Ui.RequestDiaryChanged -> state { copy(requestCanViewDiary = event.canViewDiary) }

            StudentCoachingEvent.Ui.SendRequestClicked -> {
                val coachId = state.coachIdInput.trim()
                if (state.isRequesting) return
                if (coachId.isEmpty() || coachId == state.currentUserId.raw) {
                    news(StudentCoachingNews.ShowSnackbar("Введите имя пользователя, почту или ID тренера, не свой"))
                    return
                }
                state { copy(isRequesting = true, found = emptyList()) }
                commands(
                    if (PeopleQuery.isSearch(coachId)) {
                        StudentCoachingCommand.SearchPeople(coachId)
                    } else {
                        StudentCoachingCommand.RequestCoach(UserId(coachId), state.requestCanViewDiary)
                    },
                )
            }

            is StudentCoachingEvent.Ui.DiaryConsentChanged -> {
                val link = state.links.firstOrNull { it.id == event.linkId }
                // В приглашении выбор уходит вместе с ответом; у своей заявки и действующей связи меняется сразу.
                if (link == null || link.awaitsMyAnswer()) {
                    state { copy(diaryConsentOverrides = diaryConsentOverrides + (event.linkId to event.canViewDiary)) }
                } else {
                    change(event.linkId, StudentCoachingCommand.UpdateDiaryAccess(event.linkId, event.canViewDiary))
                }
            }

            // Замеры и фото открываются отдельно от дневника и сразу, пока связь действует.
            is StudentCoachingEvent.Ui.ProgressConsentChanged ->
                change(event.linkId, StudentCoachingCommand.UpdateProgressAccess(event.linkId, event.canViewProgress))

            is StudentCoachingEvent.Ui.AcceptInviteClicked -> change(
                event.linkId,
                StudentCoachingCommand.RespondInvite(
                    linkId = event.linkId,
                    accept = true,
                    canViewDiary = state.diaryConsentOverrides[event.linkId]
                        ?: state.links.firstOrNull { it.id == event.linkId }?.canViewDiary,
                ),
            )

            is StudentCoachingEvent.Ui.DeclineInviteClicked ->
                change(event.linkId, StudentCoachingCommand.RespondInvite(event.linkId, accept = false))

            is StudentCoachingEvent.Ui.RevokeCoachClicked ->
                change(event.linkId, StudentCoachingCommand.EndLink(event.linkId))

            is StudentCoachingEvent.Internal.DataLoaded -> state {
                copy(
                    links = event.links,
                    coachNames = event.coachNames,
                    coachAvatars = event.coachAvatars,
                    dayNotes = event.dayNotes,
                    content = StudentCoachingState.Content.Loaded,
                )
            }

            is StudentCoachingEvent.Internal.LoadFailed -> state {
                copy(
                    content = StudentCoachingState.Content.Error(
                        ErrorMessageFormatter.format(event.error, "Не удалось загрузить тренеров"),
                    ),
                )
            }

            is StudentCoachingEvent.Internal.LinkChanged -> {
                val updated = event.updatedLink
                state {
                    copy(
                        busyLinkIds = busyLinkIds - updated.id,
                        diaryConsentOverrides = diaryConsentOverrides - updated.id,
                        // Ответ на изменение связи приходит без замечания тренера: прежнее не теряем.
                        links = links.map {
                            if (it.id == updated.id) updated.copy(feedback = updated.feedback ?: it.feedback) else it
                        },
                    )
                }
                news(StudentCoachingNews.ShowSnackbar(describe(updated)))
            }

            is StudentCoachingEvent.Internal.LinkFailed -> {
                state { copy(busyLinkIds = busyLinkIds - event.linkId) }
                news(StudentCoachingNews.ShowSnackbar(failureMessage(event.error, "Не удалось изменить связь")))
            }

            is StudentCoachingEvent.Internal.RequestSent -> {
                state {
                    copy(
                        isRequesting = false,
                        coachIdInput = "",
                        links = links.filterNot { it.id == event.link.id } + event.link,
                    )
                }
                news(StudentCoachingNews.ShowSnackbar(describe(event.link)))
                // Имя нового тренера подгрузится вместе со списком.
                commands(StudentCoachingCommand.LoadData(state.currentUserId))
            }

            is StudentCoachingEvent.Internal.RequestFailed -> {
                state { copy(isRequesting = false) }
                news(StudentCoachingNews.ShowSnackbar(failureMessage(event.error, "Не удалось отправить заявку")))
            }
        }
    }

    private fun NextBuilder<StudentCoachingState, StudentCoachingCommand, StudentCoachingNews>.change(
        linkId: CoachLinkId,
        command: StudentCoachingCommand,
    ) {
        if (linkId in state.busyLinkIds) return
        state { copy(busyLinkIds = busyLinkIds + linkId) }
        commands(command)
    }

    private fun CoachStudentLink.awaitsMyAnswer(): Boolean =
        status == CoachLinkStatus.PENDING && initiator == CoachLinkInitiator.COACH

    private fun describe(link: CoachStudentLink): String = when (link.status) {
        CoachLinkStatus.ACTIVE ->
            if (link.canViewDiary) "Тренер подключён, дневник открыт" else "Тренер подключён, дневник закрыт"
        CoachLinkStatus.PENDING -> "Заявка отправлена, ждём ответа тренера"
        CoachLinkStatus.REVOKED -> "Связь с тренером прекращена"
        CoachLinkStatus.UNSPECIFIED -> "Связь обновлена"
    }

    private fun failureMessage(error: Throwable, fallback: String): String = when {
        error is DomainError.NetworkUnavailable -> "Нет связи с сервером"
        error is DomainError.ValidationError && error.field == "precondition" -> "Связь уже изменилась: обновите список"
        else -> fallback
    }
}
