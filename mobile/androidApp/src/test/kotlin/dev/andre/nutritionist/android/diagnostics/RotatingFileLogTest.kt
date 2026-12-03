package dev.andre.nutritionist.android.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RotatingFileLogTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun linesAreStampedAndTheOldFileIsDroppedWhenTwoFillUp() {
        val log = RotatingFileLog(folder.newFolder("journal"), maxBytes = 120, now = { 0L })

        repeat(12) { log.append("event number $it") }

        val files = log.files()
        assertEquals(listOf("journal.1.log", "journal.log"), files.map { it.name })
        val lines = files.flatMap { it.readLines() }
        assertTrue(lines.all { it.contains(" event number ") })
        assertTrue(lines.last().endsWith("event number 11"))
        // Самые ранние записи уже стёрты: журнал не растёт без предела.
        assertTrue(lines.none { it.endsWith("event number 0") })
    }
}
