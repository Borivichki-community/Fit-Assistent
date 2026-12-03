package dev.andre.nutritionist.presentation.statistics

import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.model.StatisticsPeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

class StatisticsUpdate :
    DslUpdate<StatisticsState, StatisticsEvent, StatisticsCommand, StatisticsNews>() {

    override fun NextBuilder<StatisticsState, StatisticsCommand, StatisticsNews>.update(
        event: StatisticsEvent,
    ) {
        when (event) {
            is StatisticsEvent.Ui -> onUi(event)
            is StatisticsEvent.Internal -> onInternal(event)
        }
    }

    private fun NextBuilder<StatisticsState, StatisticsCommand, StatisticsNews>.onUi(
        event: StatisticsEvent.Ui,
    ) {
        when (event) {
            is StatisticsEvent.Ui.Opened -> {
                // Повторное открытие обновляет данные на месте, без мигания загрузки.
                val isSameUser = state.userId == event.userId
                state {
                    copy(
                        userId = event.userId,
                        content = if (isSameUser) content else StatisticsState.Content.Loading,
                    )
                }
                commands(StatisticsCommand.Load(StatisticsRequest(event.userId, state.period, state.anchor)))
                commands(StatisticsCommand.CheckNotifications(event.userId))
            }

            is StatisticsEvent.Ui.PeriodSelected -> {
                if (event.period != state.period) show(event.period, anchor = null)
            }

            StatisticsEvent.Ui.PreviousClicked -> {
                val shown = shownStatistics() ?: return
                if (shown.period == StatisticsPeriod.ALL_TIME) return
                show(shown.period, shown.from.minus(1, DateTimeUnit.DAY))
            }

            StatisticsEvent.Ui.NextClicked -> {
                val shown = shownStatistics() ?: return
                if (shown.period == StatisticsPeriod.ALL_TIME || shown.to >= shown.today) return
                val next = shown.to.plus(1, DateTimeUnit.DAY)
                show(shown.period, next.takeIf { it < shown.today })
            }

            is StatisticsEvent.Ui.BarSelected -> state { copy(selectedDate = event.date) }
            StatisticsEvent.Ui.DaysToggled -> state { copy(isDaysExpanded = !isDaysExpanded) }
            StatisticsEvent.Ui.MacrosToggled -> state { copy(isMacrosExpanded = !isMacrosExpanded) }

            StatisticsEvent.Ui.Retry -> show(state.period, state.anchor)

            StatisticsEvent.Ui.NotificationsClicked -> news(StatisticsNews.OpenNotifications)
        }
    }

    private fun NextBuilder<StatisticsState, StatisticsCommand, StatisticsNews>.onInternal(
        event: StatisticsEvent.Internal,
    ) {
        when (event) {
            is StatisticsEvent.Internal.Loaded -> {
                if (event.request != state.request()) return
                state { copy(content = StatisticsState.Content.Success(event.statistics)) }
            }

            is StatisticsEvent.Internal.LoadFailed -> {
                // Неудачное фоновое обновление не заменяет уже показанные данные.
                if (event.request != state.request() || state.content is StatisticsState.Content.Success) return
                state { copy(content = StatisticsState.Content.Error) }
            }

            is StatisticsEvent.Internal.NotificationsChecked ->
                state { copy(hasNotifications = event.hasNotifications) }
        }
    }

    private fun NextBuilder<StatisticsState, StatisticsCommand, StatisticsNews>.show(
        period: StatisticsPeriod,
        anchor: LocalDate?,
    ) {
        state {
            copy(
                period = period,
                anchor = anchor,
                selectedDate = null,
                isDaysExpanded = false,
                content = StatisticsState.Content.Loading,
            )
        }
        commands(StatisticsCommand.Load(StatisticsRequest(state.userId, period, anchor)))
    }

    private fun NextBuilder<StatisticsState, StatisticsCommand, StatisticsNews>.shownStatistics() =
        (state.content as? StatisticsState.Content.Success)?.statistics

    private fun StatisticsState.request() = StatisticsRequest(userId, period, anchor)
}
