package dev.andre.nutritionist.presentation.notifications

import dev.andre.nutritionist.presentation.inbox.InboxTextFormatter
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.notification.AppNotification
import dev.andre.nutritionist.presentation.formatters.CountFormatter

/** Тексты уведомлений: общие для экрана и системных уведомлений. */
object NotificationTextFormatter {

    fun title(notification: AppNotification): String = when (notification) {
        is AppNotification.CoachInvite -> "Приглашение от тренера"
        is AppNotification.SyncProblem ->
            if (notification.failedCount > 0) "Ошибка синхронизации" else "Ожидает синхронизации"
        is AppNotification.CoachingUpdate -> InboxTextFormatter.title(notification.entry)
    }

    fun description(notification: AppNotification): String = when (notification) {
        is AppNotification.CoachInvite -> {
            val coach = notification.coachName ?: "Тренер ${notification.coachId.raw.take(ID_PREVIEW)}"
            val access = if (notification.canViewDiary) " и просит доступ к дневнику" else ""
            "$coach приглашает вас в ученики$access"
        }
        is AppNotification.SyncProblem -> listOfNotNull(
            notification.failedCount.takeIf { it > 0 }?.let { "Не отправлено: ${records(it)}" },
            notification.pendingCount.takeIf { it > 0 }?.let { "В очереди: ${records(it)}" },
        ).joinToString(". ") + ". Записи сохранены на устройстве"
        is AppNotification.CoachingUpdate -> InboxTextFormatter.description(notification.entry)
    }

    fun reminderTitle(meal: MealType): String = when (meal) {
        MealType.BREAKFAST -> "Завтрак"
        MealType.LUNCH -> "Обед"
        MealType.DINNER -> "Ужин"
        MealType.SNACK -> "Перекус"
    }

    fun reminderBody(meal: MealType): String =
        "Не забудьте добавить ${reminderTitle(meal).lowercase()} в дневник"

    private fun records(count: Int): String =
        CountFormatter.plural(count.toLong(), "запись", "записи", "записей")

    private const val ID_PREVIEW = 8
}
