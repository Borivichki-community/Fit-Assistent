package dev.andre.nutritionist.presentation.payments

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.CoachSubscription
import dev.andre.nutritionist.domain.model.CoachSubscriptionStatus
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.PaymentProvider
import dev.andre.nutritionist.domain.model.PaymentReceipt
import dev.andre.nutritionist.domain.model.PaymentRequest
import dev.andre.nutritionist.domain.model.PaymentSettings
import dev.andre.nutritionist.domain.model.PlanPurchase
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.payment.PaymentCancelledException
import dev.andre.nutritionist.domain.payment.PaymentLauncher
import dev.andre.nutritionist.domain.repository.PaymentRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FakePaymentRepository : PaymentRepository {
    val settings = PaymentSettings(isEnabled = true, isTestMode = true, commissionPercent = 15, coachSubscriptionPrice = Money(9_900))
    var subscriptionFailure: Throwable? = null
    var payFailure: Throwable? = null
    val usedKeys = mutableListOf<IdempotencyKey>()
    val autoRenewCalls = mutableListOf<Boolean>()

    var current = CoachSubscription(COACH, CoachSubscriptionStatus.NONE, false, false, Money(9_900), null)

    override suspend fun settings(): Result<PaymentSettings> = Result.success(settings)

    override suspend fun buyPlan(planId: MealPlanTemplateId, receipt: PaymentReceipt, key: IdempotencyKey): Result<PlanPurchase> {
        usedKeys += key
        payFailure?.let { return Result.failure(it) }
        return Result.success(PlanPurchase("Сушка", Money(50_000), Money(7_500), Money(42_500)))
    }

    override suspend fun subscription(coachId: UserId): Result<CoachSubscription> =
        subscriptionFailure?.let { Result.failure(it) } ?: Result.success(current)

    override suspend fun subscribe(coachId: UserId, receipt: PaymentReceipt, key: IdempotencyKey): Result<CoachSubscription> {
        usedKeys += key
        payFailure?.let { return Result.failure(it) }
        current = current.copy(status = CoachSubscriptionStatus.ACTIVE, isActive = true, autoRenew = true, periodEnd = END)
        return Result.success(current)
    }

    override suspend fun setAutoRenew(coachId: UserId, autoRenew: Boolean): Result<CoachSubscription> {
        autoRenewCalls += autoRenew
        current = current.copy(autoRenew = autoRenew)
        return Result.success(current)
    }

    companion object {
        val COACH = UserId("coach-1")
        val END: Instant = Instant.parse("2027-01-10T09:00:00Z")
    }
}

class FakePaymentLauncher : PaymentLauncher {
    var cancel = false
    val requests = mutableListOf<PaymentRequest>()

    override suspend fun pay(request: PaymentRequest): PaymentReceipt {
        requests += request
        if (cancel) throw PaymentCancelledException()
        return PaymentReceipt(PaymentProvider.TEST, "test:${requests.size}")
    }
}

class PaymentFeatureTest {
    private val update = PaymentUpdate()
    private val plan = PaymentSubject.Plan(MealPlanTemplateId("plan-1"), "Сушка", Money(50_000))
    private val coach = PaymentSubject.Coach(FakePaymentRepository.COACH, "Анна")
    private val repository = FakePaymentRepository()
    private val launcher = FakePaymentLauncher()
    private val handler = PaymentCommandsFlowHandler(repository, launcher)

    private fun ready(subject: PaymentSubject, subscription: CoachSubscription? = null) =
        PaymentState(subject = subject, content = PaymentState.Content.Ready(repository.settings, subscription))

    @Test
    fun `pay starts a payment once while it is running`() {
        val next = update.update(ready(plan), PaymentEvent.Ui.PayClicked)
        val paying = requireNotNull(next.state)

        assertTrue(paying.isPaying)
        assertEquals(listOf(PaymentCommand.Pay(plan, Money(50_000), null)), next.commands)
        assertTrue(update.update(paying, PaymentEvent.Ui.PayClicked).commands.isEmpty())
    }

    @Test
    fun `failed payment keeps the attempt key and the retry reuses it`() = runTest {
        repository.payFailure = DomainError.NetworkUnavailable("offline")
        val first = handler.handle(flowOf(PaymentCommand.Pay(plan, Money(50_000), null))).toList()
        val key = assertIs<PaymentEvent.Internal.AttemptStarted>(first.first()).key
        assertIs<PaymentEvent.Internal.PaymentFailed>(first.last())

        var state = ready(plan).copy(isPaying = true)
        first.forEach { event -> state = update.update(state, event).state ?: state }
        assertEquals(key, state.attempt)
        assertFalse(state.isPaying)

        repository.payFailure = null
        val retry = update.update(state, PaymentEvent.Ui.PayClicked)
        assertEquals(PaymentCommand.Pay(plan, Money(50_000), key), retry.commands.single())
        val second = handler.handle(flowOf(retry.commands.single())).toList()
        assertIs<PaymentEvent.Internal.PlanPaid>(second.single())
        assertEquals(listOf(key, key), repository.usedKeys)
    }

    @Test
    fun `bought plan opens it and clears the attempt`() {
        val state = ready(plan).copy(isPaying = true, attempt = IdempotencyKey("k"))
        val next = update.update(state, PaymentEvent.Internal.PlanPaid(PlanPurchase("Сушка", Money(50_000), Money(7_500), Money(42_500))))

        assertNull(next.state?.attempt)
        assertEquals(PaymentNews.PlanOpened(plan.planId), next.news.first())
    }

    @Test
    fun `cancelled payment window changes nothing`() = runTest {
        launcher.cancel = true
        val events = handler.handle(flowOf(PaymentCommand.Pay(coach, Money(9_900), IdempotencyKey("k")))).toList()

        assertEquals(listOf<PaymentEvent>(PaymentEvent.Internal.PaymentCancelled), events)
        assertTrue(repository.usedKeys.isEmpty())
    }

    @Test
    fun `subscription flow and auto renew switch`() = runTest {
        val loaded = handler.handle(flowOf(PaymentCommand.Load(coach))).toList().single()
        var state = update.update(PaymentState(subject = coach), loaded).state ?: error("no state")

        state = requireNotNull(update.update(state, PaymentEvent.Ui.PayClicked).state)
        handler.handle(flowOf(PaymentCommand.Pay(coach, Money(9_900), null))).toList().forEach { event ->
            state = update.update(state, event).state ?: state
        }
        val subscription = assertIs<PaymentState.Content.Ready>(state.content).subscription
        assertEquals(true, subscription?.isActive)

        val off = update.update(state, PaymentEvent.Ui.AutoRenewChanged(false))
        assertEquals(false, assertIs<PaymentState.Content.Ready>(off.state?.content).subscription?.autoRenew)
        assertEquals(PaymentCommand.SetAutoRenew(coach.coachId, false), off.commands.single())

        // Сервер не согласился: переключатель возвращается.
        val reverted = update.update(requireNotNull(off.state), PaymentEvent.Internal.AutoRenewFailed(PaymentFailure.OFFLINE))
        assertEquals(true, assertIs<PaymentState.Content.Ready>(reverted.state?.content).subscription?.autoRenew)
    }

    @Test
    fun `offline load without cache shows an error, not a fake status`() = runTest {
        repository.subscriptionFailure = DomainError.NetworkUnavailable("offline")
        val event = handler.handle(flowOf(PaymentCommand.Load(coach))).toList().single()

        assertEquals(PaymentEvent.Internal.LoadFailed(PaymentFailure.OFFLINE), event)
    }

    @Test
    fun `mapper builds labels for an active and an expired subscription`() {
        val mapper = PaymentUiStateMapper(TimeZone.UTC)
        val active = CoachSubscription(coach.coachId, CoachSubscriptionStatus.ACTIVE, true, true, Money(9_900), FakePaymentRepository.END)

        val ui = assertIs<PaymentUiState.Content.Ready>(mapper.map(ready(coach, active)).content)
        assertEquals("Подписка действует до 10.01.2027", ui.statusLabel)
        assertFalse(ui.isPayVisible)
        assertTrue(ui.showAutoRenew)
        assertEquals("Тестовый режим: деньги не списываются", ui.testModeNote)

        val expired = active.copy(status = CoachSubscriptionStatus.EXPIRED, isActive = false, autoRenew = false)
        val ended = assertIs<PaymentUiState.Content.Ready>(mapper.map(ready(coach, expired)).content)
        assertEquals("Подписка закончилась — доступ к тренеру закрыт", ended.statusLabel)
        assertTrue(ended.payButtonLabel.startsWith("Возобновить за 99"))
        assertFalse(ended.showAutoRenew)
    }
}
