package dev.andre.nutritionist.presentation.progress

import dev.andre.nutritionist.domain.model.ProgressEntry
import dev.andre.nutritionist.domain.model.ProgressMetric
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate

/** Замеры по дням: свои с правкой или замеры клиента только для просмотра. */
data class ProgressState(
    val userId: UserId = UserId(""),
    val isOwn: Boolean = true,
    val today: LocalDate = LocalDate(1970, 1, 1),
    /** От новых к старым, как они лежат на устройстве. */
    val entries: List<ProgressEntry> = emptyList(),
    val metric: ProgressMetric = ProgressMetric.WEIGHT,
    /** День, выбранный в календаре; пока не выбран, показывается сегодняшний. */
    val selectedDay: LocalDate? = null,
    val editor: Editor? = null,
    val notice: String? = null,
    val isRefreshing: Boolean = false,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data object Loaded : Content
    }

    data class Editor(
        val day: LocalDate,
        /** Введённый текст по показателям. */
        val values: Map<ProgressMetric, String> = emptyMap(),
        val comment: String = "",
        /** За этот день замеры уже есть: их можно удалить. */
        val isStored: Boolean = false,
        val isSaving: Boolean = false,
        val error: String? = null,
    )
}

sealed interface ProgressEvent {
    sealed interface Ui : ProgressEvent {
        data class Load(val userId: UserId, val isOwn: Boolean) : Ui
        data object Refresh : Ui
        data class MetricSelected(val metric: ProgressMetric) : Ui
        data object AddClicked : Ui
        data class DayClicked(val day: LocalDate) : Ui

        /** День, выбранный в календаре сверху. */
        data class DaySelected(val day: LocalDate) : Ui

        /** Неделя назад (-1) или вперёд (+1) с тем же днём недели. */
        data class WeekShifted(val delta: Int) : Ui

        /** Полночь выбранной даты по UTC, как отдаёт календарь. */
        data class DayPicked(val utcDateMillis: Long) : Ui
        data class ValueChanged(val metric: ProgressMetric, val text: String) : Ui
        data class CommentChanged(val text: String) : Ui
        data object SaveClicked : Ui
        data object DeleteClicked : Ui
        data object EditorDismissed : Ui
    }

    sealed interface Internal : ProgressEvent {
        data class Observed(val userId: UserId, val entries: List<ProgressEntry>) : Internal
        data object Refreshed : Internal
        data class RefreshFailed(val error: Throwable) : Internal
        data class Saved(val isRemoved: Boolean) : Internal
        data object SaveFailed : Internal
    }
}

sealed interface ProgressCommand {
    data class Observe(val userId: UserId) : ProgressCommand
    data class Refresh(val userId: UserId, val from: LocalDate, val to: LocalDate) : ProgressCommand
    data class Save(val userId: UserId, val entry: ProgressEntry) : ProgressCommand
}

sealed interface ProgressNews {
    data class ShowSnackbar(val message: String) : ProgressNews
}
