package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.presentation.formatters.DateFormatter
import dev.andre.nutritionist.presentation.model.toPersonUiModel
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.CoachLinkInitiator
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.presentation.formatters.AuthorNameFormatter
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

class StudentCoachingUiStateMapper(
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : UiStateMapper<StudentCoachingState, StudentCoachingUiState> {

    override fun map(state: StudentCoachingState): StudentCoachingUiState {
        val content = when (val c = state.content) {
            StudentCoachingState.Content.Loading -> StudentCoachingUiState.Content.Loading
            StudentCoachingState.Content.Loaded -> {
                val pending = state.links.filter { it.status == CoachLinkStatus.PENDING }
                StudentCoachingUiState.Content.Success(
                    pendingInvites = pending
                        .filter { it.initiator == CoachLinkInitiator.COACH }
                        .map { it.toUiModel(state) },
                    activeCoaches = state.links
                        .filter { it.status == CoachLinkStatus.ACTIVE }
                        .map { it.toUiModel(state) },
                    sentRequests = pending
                        .filter { it.initiator == CoachLinkInitiator.STUDENT }
                        .map { it.toUiModel(state) },
                )
            }
            is StudentCoachingState.Content.Error -> StudentCoachingUiState.Content.Error(c.message)
        }
        return StudentCoachingUiState(
            currentUserId = state.currentUserId.raw,
            coachIdInput = state.coachIdInput,
            found = state.found.map { it.toPersonUiModel() },
            requestCanViewDiary = state.requestCanViewDiary,
            canSendRequest = state.coachIdInput.isNotBlank() && !state.isRequesting,
            content = content,
        )
    }

    private fun CoachStudentLink.toUiModel(state: StudentCoachingState): StudentCoachInviteUiModel {
        val consent = state.diaryConsentOverrides[id] ?: canViewDiary
        val name = AuthorNameFormatter.format(coachId, state.coachNames[coachId])
        val day = createdAt?.toLocalDateTime(timeZone())?.date?.let(DateFormatter::formatDayMonth)
        return StudentCoachInviteUiModel(
            linkId = id,
            coachLabel = "Тренер: $name",
            coachId = coachId,
            coachName = name,
            avatar = state.coachAvatars[coachId]?.let { PhotoRef(PhotoKind.AVATAR, it) },
            statusLabel = when (status) {
                CoachLinkStatus.ACTIVE -> "Тренер ведёт вас"
                CoachLinkStatus.PENDING -> if (initiator == CoachLinkInitiator.STUDENT) "Ждёт ответа тренера" else "Ждёт вашего ответа"
                CoachLinkStatus.REVOKED -> "Отменена"
                CoachLinkStatus.UNSPECIFIED -> ""
            },
            dateLabel = day?.let {
                when (status) {
                    CoachLinkStatus.ACTIVE -> "Вместе с $it"
                    CoachLinkStatus.PENDING -> if (initiator == CoachLinkInitiator.STUDENT) "Отправлена $it" else "Пришло $it"
                    CoachLinkStatus.REVOKED, CoachLinkStatus.UNSPECIFIED -> it
                }
            },
            status = status,
            canViewDiary = consent,
            diaryAccessLabel = if (consent) "Тренер видит и правит дневник, видит нормы" else "Дневник тренеру не виден",
            canViewProgress = canViewProgress,
            progressAccessLabel = if (canViewProgress) {
                "Тренер видит замеры и фото прогресса"
            } else {
                "Замеры и фото прогресса тренеру не видны"
            },
            isBusy = id in state.busyLinkIds,
            feedback = feedback.takeIf { status == CoachLinkStatus.ACTIVE },
            dayNotes = state.dayNotes[id].orEmpty().sortedByDescending { it.date }.map { note ->
                listOfNotNull(
                    DateFormatter.formatDayMonth(note.date),
                    "одобрен".takeIf { note.approved },
                    note.comment.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
            },
        )
    }
}
