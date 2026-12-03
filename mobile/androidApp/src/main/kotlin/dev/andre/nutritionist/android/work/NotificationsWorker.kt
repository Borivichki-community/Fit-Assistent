package dev.andre.nutritionist.android.work

import dev.andre.nutritionist.domain.notification.AppNotification
import dev.andre.nutritionist.domain.usecase.GetInboxUseCase
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.notifications.NotificationChannelKind
import dev.andre.nutritionist.android.notifications.SystemNotifier
import dev.andre.nutritionist.domain.notification.AnnouncementPlan
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.core.journal.EventJournal
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import dev.andre.nutritionist.domain.usecase.GetNotificationsUseCase
import dev.andre.nutritionist.presentation.notifications.NotificationTextFormatter
import java.util.concurrent.TimeUnit
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Доставка уведомлений без push-сервера: приложение само опрашивает приглашения, события тренера и клиента
 * и локальные ошибки синхронизации. Android запускает периодическую задачу не чаще раза в 15 минут.
 */
class NotificationsWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params), KoinComponent {

    private val authRepository: AuthRepository by inject()
    private val socialRepository: SocialRepository by inject()
    private val getNotifications: GetNotificationsUseCase by inject()
    private val getInbox: GetInboxUseCase by inject()
    private val settingsRepository: AppSettingsRepository by inject()
    private val notifier: SystemNotifier by inject()

    override suspend fun doWork(): Result {
        if (!authRepository.isAuthenticated()) return Result.success()
        val userId = authRepository.getUserId() ?: return Result.success()
        // Имя нужно, чтобы публикации пользователя показывались с автором; ошибка не критична.
        authRepository.getUserDisplayName()?.let { socialRepository.updateMyPublicProfile(displayName = it) }

        val feed = getNotifications(userId).getOrNull() ?: return Result.success()
        val settings = settingsRepository.settings.value
        if (!settings.systemAlertsEnabled) return Result.success()
        // null означает, что ленту получить не удалось: прежние отметки о показе сохраняются.
        // Сохранённая копия не говорит о новом: без ответа сервера прежние отметки о показе не меняются.
        val updates = getInbox(userId).getOrNull()?.takeIf { !it.isOffline }?.entries
            ?.map { AppNotification.CoachingUpdate(userId, it) }
        val plan = AnnouncementPlan.of(feed, settings.announcedNotificationKeys, userId, updates)
        val shown = plan.toAnnounce.filter { notification ->
            notifier.show(
                channel = NotificationChannelKind.ALERTS,
                key = notification.key,
                title = NotificationTextFormatter.title(notification),
                body = NotificationTextFormatter.description(notification),
                opensInbox = notification !is AppNotification.SyncProblem,
            )
        }
        settingsRepository.update {
            it.copy(announcedNotificationKeys = plan.stillAnnounced + shown.map { item -> item.key })
        }
        EventJournal.write("work", "NotificationsWorker success shown=${shown.size}")
        return Result.success()
    }

    companion object {
        private const val PERIODIC_NAME = "notifications-periodic"
        private const val NOW_NAME = "notifications-now"
        private const val PERIOD_MINUTES = 15L

        fun schedule(context: Context) {
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val manager = WorkManager.getInstance(context)
            manager.enqueueUniquePeriodicWork(
                PERIODIC_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<NotificationsWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .build(),
            )
            checkNow(context)
        }

        fun checkNow(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                NOW_NAME,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<NotificationsWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build(),
            )
        }
    }
}
