package dev.andre.nutritionist.presentation.statistics

import dev.andre.nutritionist.domain.model.NutritionStatistics
import dev.andre.nutritionist.domain.model.StatisticsPeriod
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate

data class StatisticsState(
    val userId: UserId = UserId(""),
    val period: StatisticsPeriod = StatisticsPeriod.WEEK,
    /** Любой день выбранного периода; null означает текущий. */
    val anchor: LocalDate? = null,
    val selectedDate: LocalDate? = null,
    val isDaysExpanded: Boolean = false,
    val isMacrosExpanded: Boolean = false,
    val hasNotifications: Boolean = false,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data class Success(val statistics: NutritionStatistics) : Content
        data object Error : Content
    }
}

sealed interface StatisticsEvent {
    sealed interface Ui : StatisticsEvent {
        /** Экран показан: данные перечитываются, чтобы учесть новые записи дневника. */
        data class Opened(val userId: UserId) : Ui
        data class PeriodSelected(val period: StatisticsPeriod) : Ui
        data object PreviousClicked : Ui
        data object NextClicked : Ui
        data class BarSelected(val date: LocalDate) : Ui
        data object DaysToggled : Ui
        data object MacrosToggled : Ui
        data object Retry : Ui
        data object NotificationsClicked : Ui
    }

    sealed interface Internal : StatisticsEvent {
        data class Loaded(val request: StatisticsRequest, val statistics: NutritionStatistics) : Internal
        data class LoadFailed(val request: StatisticsRequest) : Internal
        data class NotificationsChecked(val hasNotifications: Boolean) : Internal
    }
}

/** Запрошенный период; по нему отбрасываются ответы, пришедшие после смены периода. */
data class StatisticsRequest(
    val userId: UserId,
    val period: StatisticsPeriod,
    val anchor: LocalDate?,
)

sealed interface StatisticsCommand {
    data class Load(val request: StatisticsRequest) : StatisticsCommand
    data class CheckNotifications(val userId: UserId) : StatisticsCommand
}

sealed interface StatisticsNews {
    data object OpenNotifications : StatisticsNews
}
