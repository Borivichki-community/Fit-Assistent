package dev.andre.nutritionist.presentation.notifications

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.notification.AppNotification
import dev.andre.nutritionist.domain.notification.MealReminderTime

class NotificationsUiStateMapper : UiStateMapper<NotificationsState, NotificationsUiState> {

    override fun map(state: NotificationsState): NotificationsUiState = NotificationsUiState(
        reminders = MealReminderTime.entries.map { time ->
            ReminderUiModel(
                meal = time.meal,
                title = NotificationTextFormatter.reminderTitle(time.meal),
                timeLabel = "${time.hour.twoDigits()}:${time.minute.twoDigits()}",
                enabled = time.meal in state.settings.mealReminders,
            )
        },
        systemAlertsEnabled = state.settings.systemAlertsEnabled,
        content = when (val content = state.content) {
            NotificationsState.Content.Loading -> NotificationsUiState.Content.Loading
            NotificationsState.Content.Error ->
                NotificationsUiState.Content.Error("Не удалось загрузить уведомления")
            is NotificationsState.Content.Success -> NotificationsUiState.Content.Success(
                invites = content.feed.items.filterIsInstance<AppNotification.CoachInvite>().map { invite ->
                    InviteUiModel(
                        linkId = invite.linkId,
                        title = NotificationTextFormatter.title(invite),
                        description = NotificationTextFormatter.description(invite),
                        isBusy = state.busyLinkId == invite.linkId,
                    )
                },
                syncProblem = content.feed.items.filterIsInstance<AppNotification.SyncProblem>()
                    .firstOrNull()
                    ?.let { problem ->
                        SyncProblemUiModel(
                            title = NotificationTextFormatter.title(problem),
                            description = NotificationTextFormatter.description(problem),
                            isSyncing = state.isSyncing,
                        )
                    },
                warning = "Приглашения не загружены: нет связи с сервером"
                    .takeIf { content.feed.invitesUnavailable },
            )
        },
    )

    private fun Int.twoDigits(): String = toString().padStart(2, '0')
}
