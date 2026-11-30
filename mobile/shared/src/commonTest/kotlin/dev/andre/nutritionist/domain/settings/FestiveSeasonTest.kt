package dev.andre.nutritionist.domain.settings

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class FestiveSeasonTest {

    @Test
    fun decorationsLastFromTheFirstOfDecemberToTheFourteenthOfJanuary() {
        val dates = listOf(
            LocalDate(2026, 11, 30),
            LocalDate(2026, 12, 1),
            LocalDate(2026, 12, 31),
            LocalDate(2027, 1, 14),
            LocalDate(2027, 1, 15),
            LocalDate(2027, 7, 1),
        )

        assertEquals(listOf(false, true, true, true, false, false), dates.map { AppSettings().showsFestiveDecor(it) })
    }

    @Test
    fun countdownRunsThroughDecemberAndStopsAtTheHoliday() {
        val dates = listOf(LocalDate(2026, 12, 1), LocalDate(2026, 12, 31), LocalDate(2027, 1, 1))

        assertEquals(listOf(31, 1, 0), dates.map { daysUntilNewYear(it) })
    }

    @Test
    fun switchedOffDecorationsStayOffInTheSeason() {
        assertFalse(AppSettings(festiveEffectsEnabled = false).showsFestiveDecor(LocalDate(2026, 12, 31)))
    }
}
