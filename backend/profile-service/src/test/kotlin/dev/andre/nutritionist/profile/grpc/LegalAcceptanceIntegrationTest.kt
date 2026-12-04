package dev.andre.nutritionist.profile.grpc

import dev.andre.nutritionist.profile.AbstractPostgresIntegrationTest
import dev.andre.nutritionist.profile.service.LegalService
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID

class LegalAcceptanceIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var legal: LegalService

    @Test
    fun `acceptance is kept per user and version and repeating it is harmless`() {
        val user = "usr-${UUID.randomUUID()}"

        legal.accept(user, "2026-12-04")
        legal.accept(user, "2026-12-04")

        assertTrue(legal.isAccepted(user, "2026-12-04"))
        assertFalse(legal.isAccepted(user, "2027-01-01"))
        assertFalse(legal.isAccepted("other-$user", "2026-12-04"))
        assertThrows(IllegalArgumentException::class.java) { legal.accept(user, "latest") }
    }
}
