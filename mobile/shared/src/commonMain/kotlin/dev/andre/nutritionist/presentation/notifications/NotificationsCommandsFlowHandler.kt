package dev.andre.nutritionist.presentation.notifications

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.notification.ReminderScheduler
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import dev.andre.nutritionist.domain.usecase.GetNotificationsUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class NotificationsCommandsFlowHandler(
    private val getNotifications: GetNotificationsUseCase,
    private val coachingRepository: CoachingRepository,
    private val diaryRepository: DiaryRepository,
    private val settingsRepository: AppSettingsRepository,
    private val reminderScheduler: ReminderScheduler,
) : CommandsFlowHandler<NotificationsCommand, NotificationsEvent> {

    override fun handle(commands: Flow<NotificationsCommand>): Flow<NotificationsEvent> = flow {
        commands.collect { command ->
            when (command) {
                is NotificationsCommand.Load -> {
                    emit(settingsChanged())
                    emit(load(command.userId))
                }

                is NotificationsCommand.AnswerInvite -> {
                    val result = coachingRepository.respondCoachInvite(command.linkId, command.accept)
                    result.fold(
                        onSuccess = {
                            emit(NotificationsEvent.Internal.InviteResolved(command.accept))
                            emit(load(command.userId))
                        },
                        onFailure = {
                            if (it is CancellationException) throw it
                            emit(NotificationsEvent.Internal.InviteFailed)
                        },
                    )
                }

                is NotificationsCommand.RetrySync -> {
                    val result = diaryRepository.retryFailedRecords()
                    result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                    val feed = load(command.userId)
                    emit(NotificationsEvent.Internal.SyncFinished(result.isSuccess && isSynced()))
                    emit(feed)
                }

                is NotificationsCommand.SetReminder -> {
                    settingsRepository.update {
                        val meals = if (command.enabled) it.mealReminders + command.meal else it.mealReminders - command.meal
                        it.copy(mealReminders = meals)
                    }
                    reminderScheduler.apply(settingsRepository.settings.value.mealReminders)
                    emit(settingsChanged())
                }

                is NotificationsCommand.SetSystemAlerts -> {
                    settingsRepository.update { it.copy(systemAlertsEnabled = command.enabled) }
                    emit(settingsChanged())
                }
            }
        }
    }

    private fun settingsChanged(): NotificationsEvent =
        NotificationsEvent.Internal.SettingsChanged(settingsRepository.settings.value)

    private suspend fun load(userId: UserId): NotificationsEvent = getNotifications(userId).fold(
        onSuccess = { NotificationsEvent.Internal.FeedLoaded(it) },
        onFailure = { NotificationsEvent.Internal.FeedFailed },
    )

    private suspend fun isSynced(): Boolean =
        diaryRepository.getPendingRecords().isEmpty() && diaryRepository.getFailedRecords().isEmpty()
}
