package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.CoachDayNote
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId

data class StudentCoachingState(
    val currentUserId: UserId = UserId(""),
    val coachIdInput: String = "",
    val found: List<PublicProfile> = emptyList(),
    val requestCanViewDiary: Boolean = true,
    val isRequesting: Boolean = false,
    /** Выбор клиента в ещё не отвеченном приглашении. */
    val diaryConsentOverrides: Map<CoachLinkId, Boolean> = emptyMap(),
    val links: List<CoachStudentLink> = emptyList(),
    val coachNames: Map<UserId, String> = emptyMap(),
    val coachAvatars: Map<UserId, ImageId> = emptyMap(),
    val dayNotes: Map<CoachLinkId, List<CoachDayNote>> = emptyMap(),
    val busyLinkIds: Set<CoachLinkId> = emptySet(),
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data object Loaded : Content
        data class Error(val message: String) : Content
    }
}
