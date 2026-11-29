package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.IdempotencyKey

import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.MealRecord

enum class CoachClientFilter { ALL, NEEDS_ATTENTION, ACTIVE }

data class CoachClientOverview(
    val name: String? = null,
    val meals: List<MealRecord>? = null,
)

data class CoachStudentsState(
    val currentUserId: UserId = UserId(""),
    val studentIdInput: String = "",
    val canViewDiary: Boolean = true,
    val isInviting: Boolean = false,
    val links: List<CoachStudentLink> = emptyList(),
    val content: Content = Content.Loading,
    val searchQuery: String = "",
    val showInviteForm: Boolean = false,
    val feedback: FeedbackEditor? = null,
    val overview: Map<UserId, CoachClientOverview> = emptyMap(),
    val filter: CoachClientFilter = CoachClientFilter.ALL,
) {
    data class FeedbackEditor(val linkId: CoachLinkId, val text: String = "", val status: FeedbackStatus = FeedbackStatus.Draft)

    sealed interface FeedbackStatus {
        data object Draft : FeedbackStatus
        data object Sending : FeedbackStatus
        data class Failed(val key: IdempotencyKey) : FeedbackStatus
    }

    sealed interface Content {
        data object Loading : Content
        data class Loaded(val links: List<CoachStudentLink>) : Content
        data class Error(val message: String) : Content
    }
}
