package dev.andre.nutritionist.android.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.notification.MealReminderTime
import dev.andre.nutritionist.domain.notification.ReminderScheduler
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** Планирует напоминания WorkManager. Система может отложить их в режиме энергосбережения. */
class WorkManagerReminderScheduler(private val context: Context) : ReminderScheduler {

    override fun apply(meals: Set<MealType>) {
        val manager = WorkManager.getInstance(context)
        MealReminderTime.entries.forEach { time ->
            val name = workName(time.meal)
            if (time.meal in meals) {
                val request = PeriodicWorkRequestBuilder<MealReminderWorker>(PERIOD_HOURS, TimeUnit.HOURS)
                    .setInitialDelay(delayUntil(time, ZonedDateTime.now()).toMillis(), TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf(MealReminderWorker.KEY_MEAL to time.meal.name))
                    .build()
                manager.enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
            } else {
                manager.cancelUniqueWork(name)
            }
        }
    }

    companion object {
        private const val PERIOD_HOURS = 24L

        fun workName(meal: MealType): String = "meal-reminder-${meal.name}"

        /** Время до ближайшего наступления [time]; сегодняшнее прошедшее переносится на завтра. */
        fun delayUntil(time: MealReminderTime, now: ZonedDateTime): Duration {
            val today = now.withHour(time.hour).withMinute(time.minute).withSecond(0).withNano(0)
            val next = if (today.isAfter(now)) today else today.plusDays(1)
            return Duration.between(now, next)
        }
    }
}
