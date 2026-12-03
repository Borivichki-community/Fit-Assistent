package dev.andre.nutritionist.presentation.notifications

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.settings.AppSettings
import dev.andre.nutritionist.domain.usecase.NotificationFeed

data class NotificationsState(
    val userId: UserId = UserId(""),
    val settings: AppSettings = AppSettings(),
    val busyLinkId: CoachLinkId? = null,
    val isSyncing: Boolean = false,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data class Success(val feed: NotificationFeed) : Content
        data object Error : Content
    }
}

sealed interface NotificationsEvent {
    sealed interface Ui : NotificationsEvent {
        data class Load(val userId: UserId) : Ui
        data object Refresh : Ui
        data class InviteAnswered(val linkId: CoachLinkId, val accept: Boolean) : Ui
        data object RetrySyncClicked : Ui
        data class ReminderToggled(val meal: MealType, val enabled: Boolean) : Ui
        data class SystemAlertsToggled(val enabled: Boolean) : Ui
        data class PermissionResult(val granted: Boolean) : Ui
    }

    sealed interface Internal : NotificationsEvent {
        data class FeedLoaded(val feed: NotificationFeed) : Internal
        data object FeedFailed : Internal
        data class SettingsChanged(val settings: AppSettings) : Internal
        data class InviteResolved(val accepted: Boolean) : Internal
        data object InviteFailed : Internal
        data class SyncFinished(val success: Boolean) : Internal
    }
}

sealed interface NotificationsCommand {
    data class Load(val userId: UserId) : NotificationsCommand
    data class AnswerInvite(val userId: UserId, val linkId: CoachLinkId, val accept: Boolean) : NotificationsCommand
    data class RetrySync(val userId: UserId) : NotificationsCommand
    data class SetReminder(val meal: MealType, val enabled: Boolean) : NotificationsCommand
    data class SetSystemAlerts(val enabled: Boolean) : NotificationsCommand
}

sealed interface NotificationsNews {
    data class ShowMessage(val message: String) : NotificationsNews

    /** Платформа спросит разрешение на системные уведомления, если оно ещё не выдано. */
    data object RequestPermission : NotificationsNews
}
