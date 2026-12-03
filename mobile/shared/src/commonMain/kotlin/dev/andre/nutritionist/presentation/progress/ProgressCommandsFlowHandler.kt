package dev.andre.nutritionist.presentation.progress

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.repository.ProgressRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch

class ProgressCommandsFlowHandler(
    private val repository: ProgressRepository,
) : CommandsFlowHandler<ProgressCommand, ProgressEvent> {

    override fun handle(commands: Flow<ProgressCommand>): Flow<ProgressEvent> = channelFlow {
        var observation: Job? = null // mutable by design: подписка заменяется при смене пользователя
        commands.collect { command ->
            when (command) {
                is ProgressCommand.Observe -> {
                    observation?.cancel()
                    observation = launch {
                        repository.observe(command.userId).collect {
                            send(ProgressEvent.Internal.Observed(command.userId, it))
                        }
                    }
                }

                // Сохранение не ждёт, пока сервер ответит на обновление списка.
                is ProgressCommand.Refresh -> launch {
                    send(
                        repository.refresh(command.userId, command.from, command.to).fold(
                            onSuccess = { ProgressEvent.Internal.Refreshed },
                            onFailure = {
                                if (it is CancellationException) throw it
                                ProgressEvent.Internal.RefreshFailed(it)
                            },
                        ),
                    )
                }

                is ProgressCommand.Save -> launch {
                    send(
                        repository.save(command.userId, command.entry).fold(
                            onSuccess = { ProgressEvent.Internal.Saved(isRemoved = command.entry.isEmpty) },
                            onFailure = {
                                if (it is CancellationException) throw it
                                ProgressEvent.Internal.SaveFailed
                            },
                        ),
                    )
                }
            }
        }
    }
}
