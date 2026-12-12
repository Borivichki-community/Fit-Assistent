package dev.andre.nutritionist.android.ui.screens.coaching

import dev.andre.nutritionist.domain.model.UserId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkQrTest {

    @Test
    fun `a coach QR gives the coach id and role`() {
        val scanned = LinkQr.decode(LinkQr.encode("coach-1", isCoach = true))
        assertEquals(LinkQr.Scanned(UserId("coach-1"), isCoach = true), scanned)
    }

    @Test
    fun `a client QR is not a coach`() {
        assertEquals(false, LinkQr.decode(LinkQr.encode("client-7", isCoach = false))?.isCoach)
    }

    @Test
    fun `foreign codes are ignored`() {
        assertNull(LinkQr.decode("https://example.com"))
        assertNull(LinkQr.decode("fitassistant://link?user=&role=coach"))
    }
}
