package dev.andre.nutritionist.recipe

import dev.andre.nutritionist.recipe.domain.service.DayMeasurements
import dev.andre.nutritionist.recipe.domain.service.ProgressService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

class ProgressIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var progress: ProgressService

    @Test
    fun `a day is saved once, replaced and removed, and hidden from strangers`() {
        val user = "progress-${UUID.randomUUID().toString().take(8)}"
        val day = LocalDate.of(2026, 11, 30)

        progress.save(user, DayMeasurements(day, weightKg = BigDecimal("74.50")))
        progress.save(user, DayMeasurements(day, weightKg = BigDecimal("74.00"), comment = "утро"))

        val saved = progress.list(user, user, day.minusDays(1), day).single()
        assertEquals(0, BigDecimal("74.00").compareTo(saved.weightKg))
        assertEquals("утро", saved.comment)
        assertThrows(SecurityException::class.java) { progress.list("stranger", user, day, day) }

        progress.save(user, DayMeasurements(day))
        assertEquals(emptyList<DayMeasurements>(), progress.list(user, user, day, day))
    }
}
