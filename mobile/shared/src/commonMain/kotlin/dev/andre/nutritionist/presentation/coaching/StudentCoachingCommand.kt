package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.UserId

sealed interface StudentCoachingCommand {
    data class LoadData(val studentUserId: UserId) : StudentCoachingCommand
    data class RequestCoach(val coachId: UserId, val canViewDiary: Boolean) : StudentCoachingCommand
    data class SearchPeople(val query: String) : StudentCoachingCommand
    data class RespondInvite(
        val linkId: CoachLinkId,
        val accept: Boolean,
        val canViewDiary: Boolean? = null,
    ) : StudentCoachingCommand
    data class UpdateDiaryAccess(val linkId: CoachLinkId, val canViewDiary: Boolean) : StudentCoachingCommand
    data class UpdateProgressAccess(val linkId: CoachLinkId, val canViewProgress: Boolean) : StudentCoachingCommand
    data class EndLink(val linkId: CoachLinkId) : StudentCoachingCommand
}
