package dev.andre.nutritionist.domain.notification

import dev.andre.nutritionist.domain.usecase.InboxEntry
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.UserId

/** Событие, о котором стоит сообщить пользователю. [key] различает уже показанные уведомления. */
sealed interface AppNotification {
    val key: String

    data class CoachInvite(
        val linkId: CoachLinkId,
        val coachId: UserId,
        val coachName: String?,
        val canViewDiary: Boolean,
    ) : AppNotification {
        override val key: String = "invite:${linkId.raw}"
    }

    /** Новое событие от тренера или клиента. */
    data class CoachingUpdate(
        val userId: UserId,
        val entry: InboxEntry,
    ) : AppNotification {
        override val key: String = "event:${userId.raw}:${entry.event.id.raw}"
    }

    data class SyncProblem(
        val failedCount: Int,
        val pendingCount: Int,
    ) : AppNotification {
        override val key: String = "sync-failed:$failedCount"
    }
}

/** Часы напоминаний о приёмах пищи по местному времени. */
enum class MealReminderTime(val meal: MealType, val hour: Int, val minute: Int) {
    BREAKFAST(MealType.BREAKFAST, 9, 0),
    LUNCH(MealType.LUNCH, 13, 0),
    DINNER(MealType.DINNER, 19, 0),
}

/** Платформенное планирование напоминаний. */
interface ReminderScheduler {
    fun apply(meals: Set<MealType>)
}
