package dev.andre.nutritionist.android.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import javax.crypto.AEADBadTagException

class OpenOrResetTest {

    private var resets = 0 // mutable by design: счётчик сбросов в проверке

    @Test
    fun unreadableStorageIsErasedAndOpenedAgain() {
        var attempts = 0 // mutable by design: счётчик открытий в проверке

        val opened = openOrReset(
            open = { if (++attempts == 1) throw AEADBadTagException() else "storage" },
            reset = { resets++ },
        )

        assertEquals("storage", opened)
        assertEquals(1, resets)
    }

    @Test
    fun readableStorageIsKept() {
        assertEquals("storage", openOrReset(open = { "storage" }, reset = { resets++ }))
        assertEquals(0, resets)
    }

    @Test
    fun otherFailuresAreNotHidden() {
        assertThrows(IllegalStateException::class.java) {
            openOrReset<String>(open = { error("broken code") }, reset = { resets++ })
        }
        assertEquals(0, resets)
    }
}
