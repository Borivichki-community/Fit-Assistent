package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.presentation.model.PersonUiModel
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.UserId

/** Положение клиента в списке тренера. */
enum class CoachClientState { REQUEST, INVITED, NO_ACCESS, AWAITING_MENU, ONLINE, OFFLINE, UNKNOWN }

data class MacroMetricUi(
    val label: String,
    val value: String,
    val target: String?,
    val isHighlighted: Boolean = false,
)

data class CoachClientDayUi(
    val headline: String,
    val isWarning: Boolean,
    val metrics: List<MacroMetricUi>,
    /** Доля калорий от нормы от 0 до 1; null, если норма неизвестна. */
    val progress: Float?,
    val diaryLabel: String,
    val hasEntries: Boolean,
    val spendLabel: String,
)

data class CoachStudentLinkUiModel(
    val linkId: CoachLinkId,
    val studentId: UserId,
    val studentLabel: String,
    val avatar: PhotoRef? = null,
    val state: CoachClientState,
    val statusLabel: String,
    val goalLabel: String? = null,
    val canOpenDiary: Boolean = false,
    val canAssign: Boolean = false,
    val isBusy: Boolean = false,
    val feedback: String? = null,
    val feedbackEditor: FeedbackEditorUiModel? = null,
    val day: CoachClientDayUi? = null,
)

data class CoachClientFilterUiModel(val filter: CoachClientFilter, val countLabel: String)

data class FeedbackEditorUiModel(
    val text: String,
    val canEdit: Boolean,
    val canSend: Boolean,
    val showRetry: Boolean,
)

data class CoachStudentsUiState(
    val studentIdInput: String = "",
    val found: List<PersonUiModel> = emptyList(),
    val canViewDiary: Boolean = true,
    val isInviting: Boolean = false,
    val content: Content = Content.Loading,
    val searchQuery: String = "",
    val showInviteForm: Boolean = false,
    val filter: CoachClientFilter = CoachClientFilter.ALL,
    val filters: List<CoachClientFilterUiModel> = emptyList(),
) {
    sealed interface Content {
        data object Loading : Content
        data class Success(val links: List<CoachStudentLinkUiModel>) : Content
        data class Error(val message: String) : Content
    }
}
