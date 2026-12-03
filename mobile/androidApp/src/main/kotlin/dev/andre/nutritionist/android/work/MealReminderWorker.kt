package dev.andre.nutritionist.android.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.andre.nutritionist.android.notifications.NotificationChannelKind
import dev.andre.nutritionist.android.notifications.SystemNotifier
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import dev.andre.nutritionist.presentation.notifications.NotificationTextFormatter
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Ежедневное локальное напоминание об одном приёме пищи; сеть не нужна. */
class MealReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params), KoinComponent {

    private val settingsRepository: AppSettingsRepository by inject()
    private val notifier: SystemNotifier by inject()

    override suspend fun doWork(): Result {
        val meal = MealType.entries.firstOrNull { it.name == inputData.getString(KEY_MEAL) }
            ?: return Result.failure()
        if (meal in settingsRepository.settings.value.mealReminders) {
            notifier.show(
                channel = NotificationChannelKind.REMINDERS,
                key = "meal:${meal.name}",
                title = NotificationTextFormatter.reminderTitle(meal),
                body = NotificationTextFormatter.reminderBody(meal),
            )
        }
        return Result.success()
    }

    companion object {
        const val KEY_MEAL = "meal"
    }
}
