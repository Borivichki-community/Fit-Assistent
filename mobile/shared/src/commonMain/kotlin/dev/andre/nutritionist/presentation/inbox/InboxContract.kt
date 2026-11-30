package dev.andre.nutritionist.presentation.inbox

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachingEventId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.usecase.Inbox

data class InboxState(
    val userId: UserId = UserId(""),
    val busyLinkId: CoachLinkId? = null,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data class Success(val inbox: Inbox) : Content
        data object Error : Content
    }
}

sealed interface InboxEvent {
    sealed interface Ui : InboxEvent {
        data class Load(val userId: UserId) : Ui
        data object Refresh : Ui
        data class AnswerClicked(val linkId: CoachLinkId, val accept: Boolean) : Ui
        data class ItemClicked(val key: String) : Ui
        data class DeleteClicked(val key: String) : Ui
        data object ClearAllClicked : Ui
    }

    sealed interface Internal : InboxEvent {
        data class Loaded(val inbox: Inbox) : Internal
        data object LoadFailed : Internal
        data class Answered(val accepted: Boolean) : Internal
        data object AnswerFailed : Internal
    }
}

sealed interface InboxCommand {
    data class Load(val userId: UserId) : InboxCommand
    data class Answer(val linkId: CoachLinkId, val accept: Boolean) : InboxCommand
    data class Delete(val userId: UserId, val ids: List<CoachingEventId>) : InboxCommand
}

/** Экран, на котором виден предмет уведомления. */
enum class InboxTarget { COACH_CLIENTS, CLIENT_COACHES, CLIENT_PLANS }

sealed interface InboxNews {
    data class ShowMessage(val message: String) : InboxNews
    data class Open(val target: InboxTarget) : InboxNews
}
