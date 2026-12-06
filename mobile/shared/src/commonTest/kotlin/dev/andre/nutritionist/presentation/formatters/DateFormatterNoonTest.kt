package dev.andre.nutritionist.presentation.formatters

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class DateFormatterNoonTest {

    private val moscow = TimeZone.of("Europe/Moscow")

    @Test
    fun `evening moment of a day still resolves to noon of the same day`() {
        val evening = LocalDateTime(2026, 12, 7, 21, 30).toInstant(moscow)

        val noon = DateFormatter.noonOfDay(evening.toEpochMilliseconds(), moscow).toLocalDateTime(moscow)

        assertEquals(LocalDateTime(2026, 12, 7, 12, 0), noon)
    }

    @Test
    fun `afternoon moment does not slip to the next day`() {
        val afternoon = LocalDateTime(2026, 12, 7, 15, 0).toInstant(moscow)

        val noon = DateFormatter.noonOfDay(afternoon.toEpochMilliseconds(), moscow).toLocalDateTime(moscow)

        assertEquals(7, noon.day)
    }
}
