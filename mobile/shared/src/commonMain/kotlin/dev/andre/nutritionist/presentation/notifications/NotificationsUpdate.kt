package dev.andre.nutritionist.presentation.notifications

import dev.andre.nutritionist.core.kotea.DslUpdate

class NotificationsUpdate :
    DslUpdate<NotificationsState, NotificationsEvent, NotificationsCommand, NotificationsNews>() {

    override fun NextBuilder<NotificationsState, NotificationsCommand, NotificationsNews>.update(
        event: NotificationsEvent,
    ) {
        when (event) {
            is NotificationsEvent.Ui -> onUi(event)
            is NotificationsEvent.Internal -> onInternal(event)
        }
    }

    private fun NextBuilder<NotificationsState, NotificationsCommand, NotificationsNews>.onUi(
        event: NotificationsEvent.Ui,
    ) {
        when (event) {
            is NotificationsEvent.Ui.Load -> {
                state { copy(userId = event.userId) }
                commands(NotificationsCommand.Load(event.userId))
            }

            NotificationsEvent.Ui.Refresh -> {
                state { copy(content = NotificationsState.Content.Loading) }
                commands(NotificationsCommand.Load(state.userId))
            }

            is NotificationsEvent.Ui.InviteAnswered -> {
                if (state.busyLinkId != null) return
                state { copy(busyLinkId = event.linkId) }
                commands(NotificationsCommand.AnswerInvite(state.userId, event.linkId, event.accept))
            }

            NotificationsEvent.Ui.RetrySyncClicked -> {
                if (state.isSyncing) return
                state { copy(isSyncing = true) }
                commands(NotificationsCommand.RetrySync(state.userId))
            }

            is NotificationsEvent.Ui.ReminderToggled -> {
                commands(NotificationsCommand.SetReminder(event.meal, event.enabled))
                if (event.enabled) news(NotificationsNews.RequestPermission)
            }

            is NotificationsEvent.Ui.SystemAlertsToggled -> {
                commands(NotificationsCommand.SetSystemAlerts(event.enabled))
                if (event.enabled) news(NotificationsNews.RequestPermission)
            }

            is NotificationsEvent.Ui.PermissionResult -> if (!event.granted) {
                news(NotificationsNews.ShowMessage("Разрешите уведомления в настройках системы"))
            }
        }
    }

    private fun NextBuilder<NotificationsState, NotificationsCommand, NotificationsNews>.onInternal(
        event: NotificationsEvent.Internal,
    ) {
        when (event) {
            is NotificationsEvent.Internal.FeedLoaded -> state {
                copy(
                    content = NotificationsState.Content.Success(event.feed),
                    busyLinkId = null,
                    isSyncing = false,
                )
            }

            NotificationsEvent.Internal.FeedFailed -> state {
                copy(content = NotificationsState.Content.Error, busyLinkId = null, isSyncing = false)
            }

            is NotificationsEvent.Internal.SettingsChanged -> state { copy(settings = event.settings) }

            is NotificationsEvent.Internal.InviteResolved -> news(
                NotificationsNews.ShowMessage(
                    if (event.accepted) "Приглашение принято" else "Приглашение отклонено",
                ),
            )

            NotificationsEvent.Internal.InviteFailed -> {
                state { copy(busyLinkId = null) }
                news(NotificationsNews.ShowMessage("Не удалось ответить на приглашение"))
            }

            is NotificationsEvent.Internal.SyncFinished -> {
                state { copy(isSyncing = false) }
                news(
                    NotificationsNews.ShowMessage(
                        if (event.success) "Синхронизация выполнена" else "Не удалось синхронизировать дневник",
                    ),
                )
            }
        }
    }
}
