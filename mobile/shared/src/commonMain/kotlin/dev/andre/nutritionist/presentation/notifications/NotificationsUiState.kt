package dev.andre.nutritionist.presentation.notifications

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.MealType

data class InviteUiModel(
    val linkId: CoachLinkId,
    val title: String,
    val description: String,
    val isBusy: Boolean,
)

data class SyncProblemUiModel(
    val title: String,
    val description: String,
    val isSyncing: Boolean,
)

data class ReminderUiModel(
    val meal: MealType,
    val title: String,
    val timeLabel: String,
    val enabled: Boolean,
)

data class NotificationsUiState(
    val reminders: List<ReminderUiModel> = emptyList(),
    val systemAlertsEnabled: Boolean = true,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data class Success(
            val invites: List<InviteUiModel>,
            val syncProblem: SyncProblemUiModel?,
            val warning: String?,
        ) : Content

        data class Error(val message: String) : Content
    }
}
