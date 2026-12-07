package dev.andre.nutritionist.presentation.inbox

import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.model.CoachingEventType
import dev.andre.nutritionist.domain.usecase.InboxEntry

class InboxUpdate : DslUpdate<InboxState, InboxEvent, InboxCommand, InboxNews>() {

    override fun NextBuilder<InboxState, InboxCommand, InboxNews>.update(event: InboxEvent) {
        when (event) {
            is InboxEvent.Ui.Load -> {
                state {
                    if (userId == event.userId) this else InboxState(userId = event.userId)
                }
                commands(InboxCommand.Load(event.userId))
            }

            InboxEvent.Ui.Refresh -> {
                state { copy(content = InboxState.Content.Loading) }
                commands(InboxCommand.Load(state.userId))
            }

            is InboxEvent.Ui.AnswerClicked -> {
                if (state.busyLinkId != null) return
                state { copy(busyLinkId = event.linkId) }
                commands(InboxCommand.Answer(event.linkId, event.accept))
            }

            is InboxEvent.Ui.ItemClicked -> {
                val content = state.content as? InboxState.Content.Success ?: return
                val entry = content.inbox.entries.firstOrNull { it.event.id.raw == event.key } ?: return
                news(InboxNews.Open(targetOf(entry)))
            }

            is InboxEvent.Ui.DeleteClicked -> delete { it.event.id.raw == event.key }

            InboxEvent.Ui.ClearAllClicked -> delete { true }

            is InboxEvent.Internal.Loaded -> state {
                copy(content = InboxState.Content.Success(event.inbox), busyLinkId = null)
            }

            InboxEvent.Internal.LoadFailed -> {
                // Уже показанные уведомления не прячем из-за одной неудачной проверки.
                if (state.content is InboxState.Content.Success) {
                    state { copy(busyLinkId = null) }
                    news(InboxNews.ShowMessage("Не удалось обновить уведомления"))
                } else {
                    state { copy(content = InboxState.Content.Error, busyLinkId = null) }
                }
            }

            is InboxEvent.Internal.Answered -> {
                news(InboxNews.ShowMessage(if (event.accepted) "Запрос принят" else "Запрос отклонён"))
                commands(InboxCommand.Load(state.userId))
            }

            InboxEvent.Internal.AnswerFailed -> {
                state { copy(busyLinkId = null) }
                news(InboxNews.ShowMessage("Не удалось ответить: проверьте сеть"))
            }
        }
    }

    /** Уведомление исчезает сразу, отметка об удалении сохраняется локально. */
    private fun NextBuilder<InboxState, InboxCommand, InboxNews>.delete(matches: (InboxEntry) -> Boolean) {
        val content = state.content as? InboxState.Content.Success ?: return
        val (removed, kept) = content.inbox.entries.partition(matches)
        if (removed.isEmpty()) return
        commands(InboxCommand.Delete(state.userId, removed.map { it.event.id }))
        state { copy(content = InboxState.Content.Success(content.inbox.copy(entries = kept))) }
    }

    private fun targetOf(entry: InboxEntry): InboxTarget {
        if (entry.viewerIsCoach) return InboxTarget.COACH_CLIENTS
        return when (entry.event.type) {
            CoachingEventType.PLAN_PROPOSED,
            CoachingEventType.PLAN_ACCEPTED,
            CoachingEventType.PLAN_DECLINED,
            CoachingEventType.PLAN_CANCELLED,
            CoachingEventType.PLAN_SCHEDULED,
            -> InboxTarget.CLIENT_PLANS
            CoachingEventType.UNSPECIFIED,
            CoachingEventType.LINK_REQUESTED,
            CoachingEventType.LINK_INVITED,
            CoachingEventType.LINK_ACCEPTED,
            CoachingEventType.LINK_DECLINED,
            CoachingEventType.LINK_WITHDRAWN,
            CoachingEventType.LINK_ENDED,
            CoachingEventType.DIARY_ACCESS_GRANTED,
            CoachingEventType.DIARY_ACCESS_REVOKED,
            CoachingEventType.FEEDBACK_PUBLISHED,
            -> InboxTarget.CLIENT_COACHES
        }
    }
}
