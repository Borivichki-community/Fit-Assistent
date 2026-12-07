package dev.andre.nutritionist.presentation.inbox

import dev.andre.nutritionist.domain.model.CoachingEventType
import dev.andre.nutritionist.domain.usecase.InboxEntry

/** Тексты событий тренера и клиента: общие для входящих и системных уведомлений. */
object InboxTextFormatter {

    fun title(entry: InboxEntry): String {
        val own = entry.isOwnAction
        val coach = entry.viewerIsCoach
        return when (entry.event.type) {
            CoachingEventType.LINK_REQUESTED -> if (own) "Заявка отправлена" else "Пришла заявка"
            CoachingEventType.LINK_INVITED -> if (own) "Приглашение отправлено" else "Приглашение от тренера"
            CoachingEventType.LINK_ACCEPTED -> when {
                own -> if (coach) "Вы приняли клиента" else "Вы приняли тренера"
                coach -> "Клиент принял приглашение"
                else -> "Тренер принял заявку"
            }
            CoachingEventType.LINK_DECLINED -> when {
                own -> "Вы отклонили запрос"
                coach -> "Клиент отклонил приглашение"
                else -> "Тренер отклонил заявку"
            }
            CoachingEventType.LINK_WITHDRAWN -> when {
                own -> "Вы отозвали запрос"
                coach -> "Клиент отозвал заявку"
                else -> "Тренер отозвал приглашение"
            }
            CoachingEventType.LINK_ENDED -> when {
                own -> if (coach) "Вы завершили работу с клиентом" else "Вы отвязали тренера"
                coach -> "Клиент отвязал вас"
                else -> "Тренер завершил работу с вами"
            }
            CoachingEventType.DIARY_ACCESS_GRANTED ->
                if (own) "Вы открыли дневник тренеру" else "Клиент открыл дневник"
            CoachingEventType.DIARY_ACCESS_REVOKED ->
                if (own) "Вы закрыли дневник от тренера" else "Клиент закрыл дневник"
            CoachingEventType.PLAN_PROPOSED -> if (own) "План отправлен клиенту" else "Тренер предложил план"
            CoachingEventType.PLAN_ACCEPTED -> if (own) "Вы приняли план" else "Клиент принял план"
            CoachingEventType.PLAN_DECLINED -> if (own) "Вы отклонили план" else "Клиент отклонил план"
            CoachingEventType.PLAN_CANCELLED -> if (own) "Вы отозвали план" else "Тренер отозвал план"
            CoachingEventType.PLAN_SCHEDULED -> if (own) "План поставлен клиенту" else "Тренер поставил вам план"
            CoachingEventType.FEEDBACK_PUBLISHED -> if (own) "Замечание отправлено" else "Замечание тренера"
            CoachingEventType.UNSPECIFIED -> "Уведомление"
        }
    }

    fun description(entry: InboxEntry): String {
        val role = if (entry.viewerIsCoach) "Клиент" else "Тренер"
        val other = entry.counterpartName?.let { "$role $it" } ?: role
        val plan = entry.event.planTitle.takeIf { it.isNotBlank() }?.let { "«$it»" }
        return when (entry.event.type) {
            CoachingEventType.LINK_REQUESTED ->
                if (entry.isOwnAction) "$other получил вашу заявку. Ждём ответа" else "$other хочет заниматься с вами"
            CoachingEventType.LINK_INVITED ->
                if (entry.isOwnAction) "$other получил ваше приглашение" else "$other приглашает вас в ученики"
            CoachingEventType.LINK_ACCEPTED,
            CoachingEventType.LINK_DECLINED,
            CoachingEventType.LINK_WITHDRAWN,
            CoachingEventType.LINK_ENDED,
            CoachingEventType.DIARY_ACCESS_GRANTED,
            CoachingEventType.DIARY_ACCESS_REVOKED,
            CoachingEventType.UNSPECIFIED,
            -> other
            CoachingEventType.PLAN_PROPOSED,
            CoachingEventType.PLAN_ACCEPTED,
            CoachingEventType.PLAN_DECLINED,
            CoachingEventType.PLAN_CANCELLED,
            CoachingEventType.PLAN_SCHEDULED,
            -> listOfNotNull(plan, other).joinToString(" · ")
            CoachingEventType.FEEDBACK_PUBLISHED -> "$other: ${entry.event.note}"
        }
    }
}
