package dev.andre.nutritionist.presentation.progress

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ProgressEntry
import dev.andre.nutritionist.domain.model.ProgressMetric
import dev.andre.nutritionist.domain.model.UserId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

class ProgressScreenLogicTest {

    private val me = UserId("me")
    private val today = LocalDate(2026, 11, 30)
    private val first = LocalDate(2026, 11, 1)
    private val middle = LocalDate(2026, 11, 11)
    private val update = ProgressUpdate(today = { today })
    private val mapper = ProgressUiStateMapper()

    private val entries = listOf(
        ProgressEntry(today, weightKg = 79.3, comment = "После пробежки"),
        ProgressEntry(middle, waistCm = 90.0),
        ProgressEntry(first, weightKg = 80.5),
    )
    private val loaded = ProgressState(
        userId = me,
        today = today,
        entries = entries,
        content = ProgressState.Content.Loaded,
    )

    @Test
    fun loadingObservesDeviceAndAsksServerForTheLastYear() {
        val next = update.update(ProgressState(), ProgressEvent.Ui.Load(me, isOwn = true))

        assertEquals(
            listOf(
                ProgressCommand.Observe(me),
                ProgressCommand.Refresh(me, LocalDate(2025, 11, 30), LocalDate(2026, 12, 1)),
            ),
            next.commands,
        )
    }

    @Test
    fun noNetworkKeepsShownDaysAndClosedDiaryIsExplained() {
        val offline = requireNotNull(
            update.update(
                loaded,
                ProgressEvent.Internal.RefreshFailed(DomainError.NetworkUnavailable("offline")),
            ).state,
        )
        val closed = requireNotNull(
            update.update(loaded, ProgressEvent.Internal.RefreshFailed(DomainError.Forbidden("closed"))).state,
        )

        assertIs<ProgressUiState.Content.Success>(mapper.map(offline).content)
        assertTrue("сохранённые" in requireNotNull(offline.notice))
        assertTrue("не открыл замеры" in requireNotNull(closed.notice))
    }

    @Test
    fun metricsShowLatestValueChangeAndChartByDates() {
        val content = assertIs<ProgressUiState.Content.Success>(mapper.map(loaded).content)

        assertEquals(listOf("79,3 кг", "90 см"), content.metrics.map { it.valueLabel })
        assertEquals("−1,2 кг с 1 ноября", content.metrics.first().changeLabel)
        assertNull(content.metrics.last().changeLabel)
        val chart = requireNotNull(content.chart)
        assertEquals(listOf(ProgressPointUi(0f, 1f), ProgressPointUi(1f, 0f)), chart.points)
        assertEquals("Сегодня, 30 ноября", content.days.first().dateLabel)
        assertEquals("Вес 79,3 кг", content.days.first().valuesLabel)

        val waist = loaded.copy(metric = ProgressMetric.WAIST)
        val single = assertIs<ProgressUiState.Content.Success>(mapper.map(waist).content)
        assertNull(single.chart)
        assertEquals("График появится после второй отметки", single.chartHint)
    }

    @Test
    fun editorOfStoredDayIsFilledAndAnotherDayStartsEmpty() {
        val opened = requireNotNull(update.update(loaded, ProgressEvent.Ui.DayClicked(first)).state)
        assertEquals("80,5", opened.editor?.values?.get(ProgressMetric.WEIGHT))

        val millis = LocalDate(2026, 11, 20).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        val moved = requireNotNull(update.update(opened, ProgressEvent.Ui.DayPicked(millis)).state)

        assertEquals(ProgressState.Editor(LocalDate(2026, 11, 20)), moved.editor)
    }

    @Test
    fun saveSendsRoundedValuesOnceAndRejectsWrongNumbers() {
        val day = LocalDate(2026, 11, 29)
        var state = requireNotNull(update.update(loaded, ProgressEvent.Ui.DayClicked(day)).state)
        state = requireNotNull(
            update.update(state, ProgressEvent.Ui.ValueChanged(ProgressMetric.WEIGHT, "900")).state,
        )
        val rejected = update.update(state, ProgressEvent.Ui.SaveClicked)
        assertTrue(rejected.commands.isEmpty())
        assertTrue("Вес" in requireNotNull(rejected.state?.editor?.error))

        state = requireNotNull(
            update.update(state, ProgressEvent.Ui.ValueChanged(ProgressMetric.WEIGHT, "79,46")).state,
        )
        val saved = update.update(state, ProgressEvent.Ui.SaveClicked)

        assertEquals(ProgressCommand.Save(me, ProgressEntry(day, weightKg = 79.5)), saved.commands.single())
        // Повторное нажатие, пока сохранение идёт, ничего не отправляет.
        assertTrue(update.update(requireNotNull(saved.state), ProgressEvent.Ui.SaveClicked).commands.isEmpty())
    }

    @Test
    fun emptyNewDayIsNotSavedAndStoredDayCanBeDeleted() {
        val empty = requireNotNull(update.update(loaded, ProgressEvent.Ui.DayClicked(LocalDate(2026, 11, 29))).state)
        assertTrue(update.update(empty, ProgressEvent.Ui.SaveClicked).commands.isEmpty())

        val stored = requireNotNull(update.update(loaded, ProgressEvent.Ui.DayClicked(first)).state)
        val deleted = update.update(stored, ProgressEvent.Ui.DeleteClicked)

        assertEquals(ProgressCommand.Save(me, ProgressEntry(first)), deleted.commands.single())
    }

    @Test
    fun coachOnlyLooks() {
        val coach = loaded.copy(isOwn = false)

        assertNull(update.update(coach, ProgressEvent.Ui.DayClicked(first)).state)
        assertTrue(!mapper.map(coach).canEdit)
    }
}
