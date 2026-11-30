package dev.andre.nutritionist.profile.grpc

import dev.andre.nutritionist.profile.AbstractPostgresIntegrationTest
import dev.andre.nutritionist.profile.persistence.repository.ClientErrorReportRepository
import dev.andre.nutritionist.profile.service.ClientError
import dev.andre.nutritionist.profile.service.ClientErrorService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.Instant
import java.util.UUID

class ClientErrorReportIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var service: ClientErrorService

    @Autowired
    private lateinit var reports: ClientErrorReportRepository

    private fun report(
        id: String = UUID.randomUUID().toString(),
        stack: String = "java.lang.IllegalStateException",
    ) = ClientError(id, "CRASH", "boom", stack, "", "", "1.0", "14", "emulator", Instant.now())

    @Test
    fun `report is stored once cut to size and limited per day`() {
        val first = report(stack = "x".repeat(50_000))

        assertTrue(service.accept(first, "usr_reporter"))
        assertTrue(service.accept(first, "usr_reporter"))

        assertEquals(
            20_000,
            reports
                .findById(first.reportId)
                .get()
                .stackTrace
                ?.length,
        )
        repeat(99) { assertTrue(service.accept(report(), "usr_reporter")) }
        assertFalse(service.accept(report(), "usr_reporter"))
        assertThrows(IllegalArgumentException::class.java) { service.accept(report(id = "../x"), "usr_reporter") }
    }
}
