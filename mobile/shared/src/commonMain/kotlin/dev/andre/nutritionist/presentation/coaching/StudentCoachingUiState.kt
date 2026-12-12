package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.presentation.model.PersonUiModel
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.UserId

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
    /** Кому заявка или от кого приглашение: нажатие открывает его профиль. */
    val coachId: UserId = UserId(""),
    val coachName: String = "",
    val avatar: PhotoRef? = null,
    /** «Ждёт ответа», «Тренер ведёт вас». */
    val statusLabel: String = "",
    /** «Отправлена 9 декабря»; null — дата неизвестна. */
    val dateLabel: String? = null,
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
