package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink

class CoachStudentsUiStateMapper : UiStateMapper<CoachStudentsState, CoachStudentsUiState> {

    override fun map(state: CoachStudentsState): CoachStudentsUiState {
        val content = when (val c = state.content) {
            CoachStudentsState.Content.Loading -> CoachStudentsUiState.Content.Loading
            is CoachStudentsState.Content.Loaded -> CoachStudentsUiState.Content.Success(
                links = c.links.map { it.toUiModel(state.feedback) }.filter {
                    it.studentLabel.contains(state.searchQuery.trim(), ignoreCase = true)
                },
            )
            is CoachStudentsState.Content.Error -> CoachStudentsUiState.Content.Error(c.message)
        }
        return CoachStudentsUiState(
            studentIdInput = state.studentIdInput,
            canViewDiary = state.canViewDiary,
            isInviting = state.isInviting,
            content = content,
            searchQuery = state.searchQuery,
            showInviteForm = state.showInviteForm,
        )
    }

    private fun CoachStudentLink.toUiModel(editor: CoachStudentsState.FeedbackEditor?): CoachStudentLinkUiModel =
        CoachStudentLinkUiModel(
        linkId = id,
        studentId = studentId,
        studentLabel = studentId.raw,
        status = status,
        statusLabel = when (status) {
            CoachLinkStatus.PENDING -> "PENDING"
            CoachLinkStatus.ACTIVE -> "ACTIVE"
            CoachLinkStatus.REVOKED -> "REVOKED"
            CoachLinkStatus.UNSPECIFIED -> "UNSPECIFIED"
        },
        canViewDiary = canViewDiary,
        diaryAccessLabel = if (canViewDiary) "Доступ к дневнику: Да" else "Доступ к дневнику: Нет",
        canOpenDiary = status == CoachLinkStatus.ACTIVE && canViewDiary,
        feedback = feedback,
        feedbackEditor = editor?.takeIf { it.linkId == id }?.let {
            val canEdit = it.status != CoachStudentsState.FeedbackStatus.Sending
            FeedbackEditorUiModel(it.text, canEdit, canEdit && it.text.isNotBlank(), it.status is CoachStudentsState.FeedbackStatus.Failed)
        },
    )
}
