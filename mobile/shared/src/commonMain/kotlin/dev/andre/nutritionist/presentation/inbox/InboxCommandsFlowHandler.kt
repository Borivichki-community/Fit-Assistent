package dev.andre.nutritionist.presentation.inbox

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.notification.InboxIndicator
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.repository.InboxCache
import dev.andre.nutritionist.domain.usecase.GetInboxUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow

class InboxCommandsFlowHandler(
    private val getInbox: GetInboxUseCase,
    private val coachingRepository: CoachingRepository,
    private val indicator: InboxIndicator,
    private val cache: InboxCache,
) : CommandsFlowHandler<InboxCommand, InboxEvent> {

    override fun handle(commands: Flow<InboxCommand>): Flow<InboxEvent> = flow {
        commands.collect { command ->
            when (command) {
                is InboxCommand.Load -> load(command.userId)
                is InboxCommand.Delete -> cache.hide(command.userId, command.ids)
                is InboxCommand.Answer -> {
                    val result = coachingRepository.respondCoachInvite(command.linkId, command.accept)
                    result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                    emit(
                        if (result.isSuccess) {
                            InboxEvent.Internal.Answered(command.accept)
                        } else {
                            InboxEvent.Internal.AnswerFailed
                        },
                    )
                }
            }
        }
    }

    private suspend fun FlowCollector<InboxEvent>.load(userId: UserId) {
        val inbox = getInbox(userId).getOrNull()
        if (inbox == null) {
            emit(InboxEvent.Internal.LoadFailed)
            return
        }
        // Показанное считается прочитанным; отметки «новое» на экране сохраняются до следующей загрузки.
        emit(InboxEvent.Internal.Loaded(inbox))
        if (inbox.isOffline) return
        inbox.entries.maxOfOrNull { it.event.createdAt.toEpochMilliseconds() }
            ?.let { indicator.markSeen(userId, it) }
        indicator.refresh(userId)
    }
}
