package dev.andre.nutritionist.core.journal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JournalRedactorTest {

    @Test
    fun secretsAreHiddenAndOrdinaryTextIsKept() {
        val line = "Intent(data=app://oauth2redirect?code=abc123&state=xyz) user=anna@example.com " +
            "Authorization: Bearer eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIxMjM0NTYifQ.signature12 dish=Борщ 250 г"

        val hidden = JournalRedactor.hide(line)

        assertEquals(
            "Intent(data=app://oauth2redirect?code=<hidden>&state=xyz) user=<email> " +
                "Authorization: Bearer <hidden> dish=Борщ 250 г",
            hidden,
        )
    }

    @Test
    fun journalPassesLinesOnlyWhenConnected() {
        val lines = mutableListOf<String>() // mutable by design: сбор строк в проверке
        EventJournal.write("ui", "ignored")
        EventJournal.connect { lines += it }
        EventJournal.write("ui", "SlotAddClicked(slot=BREAKFAST)")
        EventJournal.connect(null)
        EventJournal.write("ui", "ignored again")

        assertEquals(listOf("ui SlotAddClicked(slot=BREAKFAST)"), lines)
        assertTrue(!EventJournal.isConnected)
    }
}
