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

data class InboxUiState(val content: Content = Content.Loading) {
    sealed interface Content {
        data object Loading : Content
        data class Success(val items: List<InboxItemUi>) : Content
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
                InboxUiState.Content.Success(content.inbox.entries.map { item(it, state, today) })
            }
        },
    )

    private fun item(entry: InboxEntry, state: InboxState, today: LocalDate): InboxItemUi {
        val linkId = entry.event.linkId.takeIf { entry.awaitsAnswer }
        return InboxItemUi(
            key = entry.event.id.raw,
            title = InboxTextFormatter.title(entry),
            description = InboxTextFormatter.description(entry),
            timeLabel = timeLabel(entry.event.createdAt, today),
            isUnread = entry.isUnread,
            answerLinkId = linkId,
            isBusy = linkId != null && linkId == state.busyLinkId,
        )
    }

    private fun timeLabel(instant: Instant, today: LocalDate): String {
        val date = instant.toLocalDateTime(timeZone()).date
        val day = when (date) {
            today -> "Сегодня"
            DateFormatter.addDays(today, -1) -> "Вчера"
            else -> DateFormatter.formatDayMonthShort(date)
        }
        return "$day, ${DateFormatter.formatTime(instant.toEpochMilliseconds(), timeZone())}"
    }
}
