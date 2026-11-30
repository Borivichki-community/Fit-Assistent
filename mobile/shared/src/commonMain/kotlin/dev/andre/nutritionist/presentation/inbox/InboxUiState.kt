package dev.andre.nutritionist.presentation.inbox

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.usecase.InboxEntry
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

data class InboxItemUi(
    val key: String,
    val title: String,
    val description: String,
    val timeLabel: String,
    val isUnread: Boolean,
    /** Не null, если на запрос можно ответить прямо отсюда. */
    val answerLinkId: CoachLinkId?,
    val isBusy: Boolean,
)

/** Уведомления одного дня под общим заголовком. */
data class InboxDayUi(val label: String, val items: List<InboxItemUi>)

data class InboxUiState(val content: Content = Content.Loading) {
    sealed interface Content {
        data object Loading : Content
        data class Success(val days: List<InboxDayUi>, val offlineNotice: String? = null) : Content
        data class Error(val message: String) : Content
    }
}

class InboxUiStateMapper(
    private val now: () -> Instant = { Clock.System.now() },
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : UiStateMapper<InboxState, InboxUiState> {

    override fun map(state: InboxState): InboxUiState = InboxUiState(
        content = when (val content = state.content) {
            InboxState.Content.Loading -> InboxUiState.Content.Loading
            InboxState.Content.Error -> InboxUiState.Content.Error("Не удалось загрузить уведомления")
            is InboxState.Content.Success -> {
                val today = now().toLocalDateTime(timeZone()).date
                InboxUiState.Content.Success(
                    days = content.inbox.entries
                        .groupBy { it.event.createdAt.toLocalDateTime(timeZone()).date }
                        .map { (date, entries) -> InboxDayUi(dayLabel(date, today), entries.map { item(it, state) }) },
                    offlineNotice = "Нет связи с сервером. Показаны сохранённые уведомления."
                        .takeIf { content.inbox.isOffline },
                )
            }
        },
    )

    private fun item(entry: InboxEntry, state: InboxState): InboxItemUi {
        val linkId = entry.event.linkId.takeIf { entry.awaitsAnswer }
        return InboxItemUi(
            key = entry.event.id.raw,
            title = InboxTextFormatter.title(entry),
            description = InboxTextFormatter.description(entry),
            timeLabel = DateFormatter.formatTime(entry.event.createdAt.toEpochMilliseconds(), timeZone()),
            isUnread = entry.isUnread,
            answerLinkId = linkId,
            isBusy = linkId != null && linkId == state.busyLinkId,
        )
    }

    private fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Сегодня"
        DateFormatter.addDays(today, -1) -> "Вчера"
        else -> DateFormatter.formatDayMonthShort(date)
    }
}
