package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.UserId

data class CoachStudentLinkUiModel(
    val linkId: CoachLinkId,
    val studentId: UserId,
    val studentLabel: String,
    val status: CoachLinkStatus,
    val statusLabel: String,
    val canViewDiary: Boolean,
    val diaryAccessLabel: String,
    val canOpenDiary: Boolean,
    val feedback: String? = null,
    val feedbackEditor: FeedbackEditorUiModel? = null,
    val nutrition: CoachClientNutritionUiModel? = null,
)

data class CoachClientNutritionUiModel(
    val calories: String,
    val proteins: String,
    val fats: String,
    val carbs: String,
    val costLabel: String?,
    val hasEntries: Boolean,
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
