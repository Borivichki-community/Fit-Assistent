package dev.andre.nutritionist.presentation.progress

import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ProgressEntry
import dev.andre.nutritionist.domain.model.ProgressMetric
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Instant

class ProgressUpdate(
    private val today: () -> LocalDate = { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date },
) : DslUpdate<ProgressState, ProgressEvent, ProgressCommand, ProgressNews>() {

    override fun NextBuilder<ProgressState, ProgressCommand, ProgressNews>.update(event: ProgressEvent) {
        when (event) {
            is ProgressEvent.Ui.Load -> {
                val day = today()
                val isSame = state.userId == event.userId && state.isOwn == event.isOwn
                state {
                    if (isSame) {
                        copy(today = day, isRefreshing = true, notice = null)
                    } else {
                        ProgressState(userId = event.userId, isOwn = event.isOwn, today = day, isRefreshing = true)
                    }
                }
                if (!isSame) commands(ProgressCommand.Observe(event.userId))
                commands(refresh(event.userId, day))
            }

            ProgressEvent.Ui.Refresh -> {
                if (state.isRefreshing) return
                state { copy(isRefreshing = true, notice = null) }
                commands(refresh(state.userId, state.today))
            }

            is ProgressEvent.Ui.MetricSelected -> state { copy(metric = event.metric) }

            ProgressEvent.Ui.AddClicked -> open(today())

            is ProgressEvent.Ui.DayClicked -> open(event.day)

            is ProgressEvent.Ui.DaySelected -> state { copy(selectedDay = minOf(event.day, today)) }

            is ProgressEvent.Ui.WeekShifted -> {
                val current = state.selectedDay ?: state.today
                val shifted = DateFormatter.addDays(current, event.delta * DAYS_IN_WEEK)
                state { copy(selectedDay = minOf(shifted, today)) }
            }

            is ProgressEvent.Ui.DayPicked -> {
                val editor = state.editor ?: return
                val day = Instant.fromEpochMilliseconds(event.utcDateMillis).toLocalDateTime(TimeZone.UTC).date
                if (day > state.today) {
                    state { copy(editor = editor.copy(error = "Будущие дни отметить нельзя")) }
                    return
                }
                val stored = state.entries.firstOrNull { it.day == day }
                val next = when {
                    stored != null -> editorOf(stored)
                    // Числа другого сохранённого дня на новый не переносятся, а только что введённые остаются.
                    editor.isStored -> ProgressState.Editor(day)
                    else -> editor.copy(day = day, error = null)
                }
                state { copy(editor = next) }
            }

            is ProgressEvent.Ui.ValueChanged -> change {
                copy(values = values + (event.metric to sanitize(event.text)), error = null)
            }

            is ProgressEvent.Ui.CommentChanged -> change {
                copy(comment = event.text.take(ProgressEntry.MAX_COMMENT), error = null)
            }

            ProgressEvent.Ui.SaveClicked -> save()

            ProgressEvent.Ui.DeleteClicked -> {
                val editor = state.editor ?: return
                if (!editor.isStored || editor.isSaving) return
                state { copy(editor = editor.copy(isSaving = true)) }
                commands(ProgressCommand.Save(state.userId, ProgressEntry(editor.day)))
            }

            ProgressEvent.Ui.EditorDismissed -> if (state.editor?.isSaving != true) state { copy(editor = null) }

            is ProgressEvent.Internal.Observed -> if (event.userId == state.userId) {
                state { copy(entries = event.entries, content = ProgressState.Content.Loaded) }
            }

            ProgressEvent.Internal.Refreshed -> state { copy(isRefreshing = false, notice = null) }

            is ProgressEvent.Internal.RefreshFailed -> state {
                val message = if (event.error is DomainError.Forbidden) {
                    "Клиент закрыл доступ к дневнику: замеры не видны"
                } else {
                    "Нет связи с сервером: показаны сохранённые замеры"
                }
                copy(isRefreshing = false, notice = message)
            }

            is ProgressEvent.Internal.Saved -> {
                state { copy(editor = null) }
                news(
                    ProgressNews.ShowSnackbar(if (event.isRemoved) "Замеры за день удалены" else "Замеры сохранены"),
                )
            }

            ProgressEvent.Internal.SaveFailed -> {
                state { copy(editor = editor?.copy(isSaving = false)) }
                news(ProgressNews.ShowSnackbar("Не удалось сохранить замеры"))
            }
        }
    }

    private fun refresh(userId: dev.andre.nutritionist.domain.model.UserId, today: LocalDate) =
        // Завтрашний день нужен тренеру: у клиента в другом часовом поясе он уже наступил.
        ProgressCommand.Refresh(userId, DateFormatter.addDays(today, -HISTORY_DAYS), DateFormatter.addDays(today, 1))

    private fun NextBuilder<ProgressState, ProgressCommand, ProgressNews>.open(day: LocalDate) {
        if (!state.isOwn || state.editor != null) return
        val stored = state.entries.firstOrNull { it.day == day }
        state { copy(editor = stored?.let(::editorOf) ?: ProgressState.Editor(day), today = maxOf(today, day)) }
    }

    private fun editorOf(entry: ProgressEntry) = ProgressState.Editor(
        day = entry.day,
        values = ProgressMetric.entries
            .mapNotNull { metric -> entry.valueOf(metric)?.let { metric to ProgressNumberFormatter.format(it) } }
            .toMap(),
        comment = entry.comment,
        isStored = true,
    )

    private fun NextBuilder<ProgressState, ProgressCommand, ProgressNews>.change(
        edit: ProgressState.Editor.() -> ProgressState.Editor,
    ) {
        val editor = state.editor ?: return
        if (!editor.isSaving) state { copy(editor = editor.edit()) }
    }

    private fun NextBuilder<ProgressState, ProgressCommand, ProgressNews>.save() {
        val editor = state.editor ?: return
        if (editor.isSaving) return
        val values = mutableMapOf<ProgressMetric, Double>() // mutable by design: накапливается по показателям
        for ((metric, text) in editor.values) {
            if (text.isBlank()) continue
            val value = text.replace(',', '.').toDoubleOrNull()?.let { (it * TENTHS).roundToInt() / TENTHS }
            if (value == null || value <= 0.0 || value > ProgressEntry.MAX_VALUE) {
                val title = ProgressNumberFormatter.title(metric)
                state { copy(editor = editor.copy(error = "$title: введите число больше 0 и не больше 500")) }
                return
            }
            values[metric] = value
        }
        val entry = ProgressEntry(
            day = editor.day,
            weightKg = values[ProgressMetric.WEIGHT],
            waistCm = values[ProgressMetric.WAIST],
            hipsCm = values[ProgressMetric.HIPS],
            chestCm = values[ProgressMetric.CHEST],
            comment = editor.comment.trim(),
        )
        // Стёртые у сохранённого дня значения удаляют его; пустой новый день сохранять нечего.
        if (entry.isEmpty && !editor.isStored) {
            state { copy(editor = editor.copy(error = "Отметьте хотя бы один показатель или комментарий")) }
            return
        }
        state { copy(editor = editor.copy(isSaving = true, error = null)) }
        commands(ProgressCommand.Save(state.userId, entry))
    }

    private fun sanitize(text: String): String =
        text.filter { it.isDigit() || it == ',' || it == '.' }.take(MAX_INPUT)

    private companion object {
        const val HISTORY_DAYS = 365
        const val DAYS_IN_WEEK = 7
        const val TENTHS = 10.0
        const val MAX_INPUT = 6
    }
}
