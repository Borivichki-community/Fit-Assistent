package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.PublicProfile

import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate

sealed interface CoachStudentsEvent {
    sealed interface Ui : CoachStudentsEvent {
        data class Load(val coachUserId: UserId) : Ui
        data object Retry : Ui
        data class SearchChanged(val value: String) : Ui
        data class FilterSelected(val filter: CoachClientFilter) : Ui
        data object InviteFormToggled : Ui
        data class OpenFeedback(val linkId: CoachLinkId) : Ui
        data class FeedbackChanged(val text: String) : Ui
        data object SendFeedback : Ui
        data object CloseFeedback : Ui
        data class StudentIdChanged(val value: String) : Ui
        data class CanViewDiaryChanged(val enabled: Boolean) : Ui
        data object InviteClicked : Ui
        data class PersonPicked(val userId: UserId) : Ui
        data class OpenDiaryClicked(val studentId: UserId) : Ui
        data class AssignMenuClicked(val studentId: UserId) : Ui
        data class AnswerRequestClicked(val linkId: CoachLinkId, val accept: Boolean) : Ui
        data class EndLinkClicked(val linkId: CoachLinkId) : Ui
        data object OpenMealPlansClicked : Ui
    }

    sealed interface Internal : CoachStudentsEvent {
        data class LinksLoaded(
            val links: List<CoachStudentLink>,
            val overview: Map<UserId, CoachClientOverview> = emptyMap(),
            val today: LocalDate,
        ) : Internal
        data class LinkChanged(val link: CoachStudentLink) : Internal
        data class LinkFailed(val linkId: CoachLinkId, val error: Throwable) : Internal
        data class LinksFailed(val error: Throwable) : Internal
        data class StudentInvited(val link: CoachStudentLink) : Internal
        data class InviteFailed(val error: Throwable) : Internal
        data class PeopleFound(val people: List<PublicProfile>) : Internal
        data class FeedbackPublished(val linkId: CoachLinkId, val text: String) : Internal
        data class FeedbackFailed(val key: IdempotencyKey) : Internal
    }
}
