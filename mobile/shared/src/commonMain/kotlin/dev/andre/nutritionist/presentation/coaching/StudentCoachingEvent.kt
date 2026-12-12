package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.CoachDayNote
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId

sealed interface StudentCoachingEvent {
    sealed interface Ui : StudentCoachingEvent {
        data class Load(val studentUserId: UserId) : Ui
        data object Retry : Ui
        data class CoachIdChanged(val value: String) : Ui
        data class RequestDiaryChanged(val canViewDiary: Boolean) : Ui
        data object SendRequestClicked : Ui
        data class PersonPicked(val userId: UserId) : Ui
        data class DiaryConsentChanged(val linkId: CoachLinkId, val canViewDiary: Boolean) : Ui
        data class ProgressConsentChanged(val linkId: CoachLinkId, val canViewProgress: Boolean) : Ui
        data class AcceptInviteClicked(val linkId: CoachLinkId) : Ui
        data class DeclineInviteClicked(val linkId: CoachLinkId) : Ui

        /** Прекращает действующую связь или отзывает свою заявку. */
        data class RevokeCoachClicked(val linkId: CoachLinkId) : Ui
    }

    sealed interface Internal : StudentCoachingEvent {
        data class DataLoaded(
            val links: List<CoachStudentLink>,
            val coachNames: Map<UserId, String> = emptyMap(),
            val dayNotes: Map<CoachLinkId, List<CoachDayNote>> = emptyMap(),
            val coachAvatars: Map<UserId, ImageId> = emptyMap(),
        ) : Internal

        data class LoadFailed(val error: Throwable) : Internal
        data class LinkChanged(val updatedLink: CoachStudentLink) : Internal
        data class LinkFailed(val linkId: CoachLinkId, val error: Throwable) : Internal
        data class RequestSent(val link: CoachStudentLink) : Internal
        data class RequestFailed(val error: Throwable) : Internal
        data class PeopleFound(val people: List<PublicProfile>) : Internal
        data class SearchFailed(val error: Throwable) : Internal
    }
}
