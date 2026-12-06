package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.presentation.model.PersonUiModel
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus

data class StudentCoachInviteUiModel(
    val linkId: CoachLinkId,
    val coachLabel: String,
    val status: CoachLinkStatus,
    val canViewDiary: Boolean,
    val diaryAccessLabel: String,
    val canViewProgress: Boolean = false,
    val progressAccessLabel: String = "",
    val isBusy: Boolean,
    val feedback: String? = null,
    /** Замечания по дням, новые сверху. */
    val dayNotes: List<String> = emptyList(),
)

data class StudentCoachingUiState(
    val currentUserId: String = "",
    val coachIdInput: String = "",
    val found: List<PersonUiModel> = emptyList(),
    val requestCanViewDiary: Boolean = true,
    val canSendRequest: Boolean = false,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data class Success(
            /** Приглашения тренеров, на которые нужно ответить. */
            val pendingInvites: List<StudentCoachInviteUiModel>,
            val activeCoaches: List<StudentCoachInviteUiModel>,
            /** Свои заявки, ожидающие ответа тренера. */
            val sentRequests: List<StudentCoachInviteUiModel> = emptyList(),
        ) : Content

        data class Error(val message: String) : Content
    }
}
