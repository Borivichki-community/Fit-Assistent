package dev.andre.nutritionist.presentation.statistics

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.usecase.GetStatisticsUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class StatisticsCommandsFlowHandler(
    private val getStatistics: GetStatisticsUseCase,
    private val hasNotifications: suspend (UserId) -> Boolean,
) : CommandsFlowHandler<StatisticsCommand, StatisticsEvent> {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun handle(commands: Flow<StatisticsCommand>): Flow<StatisticsEvent> = channelFlow {
        val loads = Channel<StatisticsCommand.Load>(Channel.UNLIMITED)

        launch {
            // Новый период отменяет чтение предыдущего.
            loads.receiveAsFlow()
                .mapLatest { load(it.request) }
                .collect { send(it) }
        }

        commands.collect { command ->
            when (command) {
                is StatisticsCommand.Load -> loads.send(command)
                is StatisticsCommand.CheckNotifications -> launch {
                    send(StatisticsEvent.Internal.NotificationsChecked(hasNotifications(command.userId)))
                }
            }
        }
        loads.close()
    }

    private suspend fun load(request: StatisticsRequest): StatisticsEvent =
        getStatistics(request.userId, request.period, request.anchor).fold(
            onSuccess = { StatisticsEvent.Internal.Loaded(request, it) },
            onFailure = { StatisticsEvent.Internal.LoadFailed(request) },
        )
}
