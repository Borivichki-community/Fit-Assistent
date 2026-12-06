package dev.andre.nutritionist.presentation.progress

import dev.andre.nutritionist.domain.model.ProgressEntry
import dev.andre.nutritionist.domain.model.UserId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class ProgressCalendarTest {

    // 30 ноября 2026 - понедельник.
    private val today = LocalDate(2026, 11, 30)
    private val update = ProgressUpdate(today = { today })
    private val mapper = ProgressUiStateMapper()
    private val loaded = ProgressState(
        userId = UserId("me"),
        today = today,
        entries = listOf(ProgressEntry(LocalDate(2026, 11, 29), weightKg = 80.0)),
        content = ProgressState.Content.Loaded,
    )

    @Test
    fun todayIsSelectedUntilADayIsPicked() {
        val ui = mapper.map(loaded)

        assertEquals(today, requireNotNull(ui.selectedDay).day)
        assertEquals("Сегодня, 30 ноября", ui.selectedDay?.dateLabel)
        assertEquals("Отметить замеры", ui.selectedDay?.actionLabel)
        assertEquals(7, ui.week.size)
        assertTrue(ui.week.single { it.day == today }.isSelected)
    }

    @Test
    fun pickedDayShowsItsMeasurementsAndOffersToChangeThem() {
        val picked = requireNotNull(
            update.update(loaded, ProgressEvent.Ui.DaySelected(LocalDate(2026, 11, 29))).state,
        )

        val ui = mapper.map(picked)

        assertEquals("Изменить замеры", ui.selectedDay?.actionLabel)
        assertTrue("80" in requireNotNull(ui.selectedDay?.valuesLabel))
        assertTrue(ui.week.single { it.day == LocalDate(2026, 11, 29) }.hasEntry)
    }

    @Test
    fun futureDaysCannotBePickedAndWeeksShiftBySeven() {
        val future = requireNotNull(update.update(loaded, ProgressEvent.Ui.DaySelected(LocalDate(2026, 12, 5))).state)
        assertEquals(today, future.selectedDay)

        val back = requireNotNull(update.update(loaded, ProgressEvent.Ui.WeekShifted(-1)).state)
        assertEquals(LocalDate(2026, 11, 23), back.selectedDay)

        val forward = requireNotNull(update.update(back, ProgressEvent.Ui.WeekShifted(1)).state)
        assertEquals(today, forward.selectedDay)
        assertFalse(mapper.map(forward).week.any { it.isSelected && it.isFuture })
    }
}
