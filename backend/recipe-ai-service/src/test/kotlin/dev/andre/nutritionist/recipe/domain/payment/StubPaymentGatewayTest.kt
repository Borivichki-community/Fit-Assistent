package dev.andre.nutritionist.recipe.domain.payment

import dev.andre.nutritionist.recipe.persistence.outbox.PaymentOutbox
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class StubPaymentGatewayTest {
    private val now = Instant.parse("2026-12-11T10:00:00Z")
    private val gateway = StubPaymentGateway(subscriptionPeriodDays = 30, now = { now })

    @Test
    fun `test receipt passes and repeats with the same transaction`() {
        val receipt = PurchaseReceipt("user", "test:abc", "MEAL_PLAN", UUID.randomUUID())

        val first = gateway.verify(receipt)

        assertEquals("stub-abc", first.transactionId)
        assertEquals(first, gateway.verify(receipt))
        assertFalse(first.isSubscription)
    }

    @Test
    fun `subscription receipt carries a month`() {
        val verified = gateway.verify(PurchaseReceipt("user", "test:s", "COACH_SUBSCRIPTION", UUID.randomUUID()))

        assertTrue(verified.isSubscription)
        assertEquals(Instant.parse("2027-01-10T10:00:00Z"), verified.expiresAt)
    }

    @Test
    fun `real-looking and declined receipts are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            gateway.verify(PurchaseReceipt("user", "eyJhbGciOi", "MEAL_PLAN", UUID.randomUUID()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            gateway.verify(PurchaseReceipt("user", StubPaymentGateway.DECLINED, "MEAL_PLAN", UUID.randomUUID()))
        }
    }

    @Test
    fun `outbox payload is valid json`() {
        assertEquals(
            """{"a":"x\"y","n":5,"b":true,"z":null}""",
            PaymentOutbox.toJson(mapOf("a" to "x\"y", "n" to 5, "b" to true, "z" to null)),
        )
    }
}
