package dev.andre.nutritionist.presentation.statistics

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.usecase.GetStatisticsUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.transformLatest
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
                .transformLatest { load(it.request) }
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

    /** Сначала то, что уже есть на устройстве, чтобы экран не ждал сервер, затем уточнённое. */
    private suspend fun FlowCollector<StatisticsEvent>.load(request: StatisticsRequest) {
        val saved = getStatistics(request.userId, request.period, request.anchor, savedOnly = true).getOrNull()
        // Пустой устройству верить нельзя: записи могли ещё не приехать с сервера.
        if (saved != null && saved.days.any { it.entriesCount > 0 }) {
            emit(StatisticsEvent.Internal.Loaded(request, saved))
        }
        emit(
            getStatistics(request.userId, request.period, request.anchor).fold(
                onSuccess = { StatisticsEvent.Internal.Loaded(request, it) },
                onFailure = { StatisticsEvent.Internal.LoadFailed(request) },
            ),
        )
    }
}
