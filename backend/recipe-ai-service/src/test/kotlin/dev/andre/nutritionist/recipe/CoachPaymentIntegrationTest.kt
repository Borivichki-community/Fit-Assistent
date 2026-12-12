package dev.andre.nutritionist.recipe

import dev.andre.nutritionist.recipe.domain.payment.PaymentProvider
import dev.andre.nutritionist.recipe.domain.service.CoachPaymentService
import dev.andre.nutritionist.recipe.domain.service.CoachingStateException
import dev.andre.nutritionist.recipe.domain.service.MealPlanService
import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import dev.andre.nutritionist.recipe.persistence.entity.CoachSubscriptionEntity
import dev.andre.nutritionist.recipe.persistence.repository.AccessGrantRepository
import dev.andre.nutritionist.recipe.persistence.repository.CoachSubscriptionRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.TestPropertySource
import java.time.Instant
import java.util.UUID

@TestPropertySource(
    properties = [
        "recipe.payments.enabled=true",
        "recipe.payments.stub-enabled=true",
        "recipe.payments.commission-percent=15",
        "recipe.payments.renewal-check-interval=PT24H",
    ],
)
class CoachPaymentIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var payments: CoachPaymentService

    @Autowired
    private lateinit var plans: MealPlanService

    @Autowired
    private lateinit var grants: AccessGrantRepository

    @Autowired
    private lateinit var subscriptions: CoachSubscriptionRepository

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val run = UUID.randomUUID().toString().take(8)
    private val coach = AuthContext("coach-$run", setOf(AuthContext.ROLE_COACH), isAuthenticated = true)
    private val client = AuthContext("client-$run", setOf(AuthContext.ROLE_USER), isAuthenticated = true)
    private val clientId = "client-$run"
    private val coachUser = "coach-$run"

    private fun paidPlan(price: Long = 50_000): UUID =
        plans
            .createMealPlan(
                title = "Сушка $run",
                description = null,
                durationDays = 7,
                visibility = "CONTENT_VISIBILITY_PUBLIC",
                accessMode = "ACCESS_MODE_PAID",
                priceAmountMinor = price,
                currency = "RUB",
                items = emptyList(),
                authContext = coach,
            ).id

    private fun outboxCount(topic: String): Int =
        checkNotNull(jdbc.queryForObject("SELECT count(*) FROM outbox_messages WHERE topic = ?", Int::class.java, topic))

    @Test
    fun `buying a plan opens it, splits the commission and repeats safely`() {
        val plan = paidPlan()
        val before = outboxCount("payments.order-succeeded")

        val first = payments.buyPlan(plan, PaymentProvider.TEST, "test:${UUID.randomUUID()}", "key-$run", client)
        val again = payments.buyPlan(plan, PaymentProvider.TEST, "test:${UUID.randomUUID()}", "key-$run", client)

        assertEquals(first.order.id, again.order.id)
        assertEquals(50_000, first.order.amountMinor)
        assertEquals(7_500, first.order.commissionMinor)
        assertEquals(42_500, first.order.sellerAmountMinor)
        assertNotNull(grants.findByUserIdAndTargetTypeAndTargetId(clientId, "MEAL_PLAN", plan))
        assertEquals(before + 1, outboxCount("payments.order-succeeded"))
    }

    @Test
    fun `a declined payment and an own plan open nothing`() {
        val plan = paidPlan()

        assertThrows(IllegalArgumentException::class.java) {
            payments.buyPlan(plan, PaymentProvider.TEST, "test:decline", "declined-$run", client)
        }
        assertThrows(CoachingStateException::class.java) {
            payments.buyPlan(plan, PaymentProvider.TEST, "test:own", "own-$run", coach)
        }
        assertEquals(null, grants.findByUserIdAndTargetTypeAndTargetId(clientId, "MEAL_PLAN", plan))
    }

    @Test
    fun `subscription renews automatically and ends when renewal is off`() {
        val coachId = coachUser
        val subscribed = payments.subscribe(coachId, PaymentProvider.TEST, "test:sub-$run", "sub-$run", client)
        assertTrue(subscribed.isActive)
        assertEquals(9_900, subscribed.priceMinor)

        // Срок вышел — автопродление продлевает ещё на месяц.
        val stored = checkNotNull(subscriptions.findByClientIdAndCoachId(clientId, coachId))
        stored.currentPeriodEnd = Instant.now().minusSeconds(60)
        subscriptions.save(stored)
        payments.renewDue()
        val renewed = checkNotNull(subscriptions.findByClientIdAndCoachId(clientId, coachId))
        assertEquals(CoachSubscriptionEntity.ACTIVE, renewed.status)
        assertTrue(renewed.currentPeriodEnd.isAfter(Instant.now()))

        // Автопродление выключено и срок вышел — доступ закрывается.
        payments.setAutoRenew(coachId, false, client)
        val ending = checkNotNull(subscriptions.findByClientIdAndCoachId(clientId, coachId))
        ending.currentPeriodEnd = Instant.now().minusSeconds(60)
        subscriptions.save(ending)
        payments.renewDue()

        val view = payments.subscription(coachId, client)
        assertFalse(view.isActive)
        assertEquals(CoachSubscriptionEntity.EXPIRED, view.subscription?.status)
        assertFalse(payments.hasActiveSubscription(clientId, coachId))
    }
}
