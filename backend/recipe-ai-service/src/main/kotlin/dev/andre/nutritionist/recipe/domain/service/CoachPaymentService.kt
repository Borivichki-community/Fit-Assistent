package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.config.PaymentProperties
import dev.andre.nutritionist.recipe.domain.payment.PaymentGateway
import dev.andre.nutritionist.recipe.domain.payment.PaymentProvider
import dev.andre.nutritionist.recipe.domain.payment.PurchaseReceipt
import dev.andre.nutritionist.recipe.domain.payment.RenewalRequest
import dev.andre.nutritionist.recipe.domain.payment.VerifiedPurchase
import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import dev.andre.nutritionist.recipe.persistence.entity.AccessGrantEntity
import dev.andre.nutritionist.recipe.persistence.entity.CoachSubscriptionEntity
import dev.andre.nutritionist.recipe.persistence.entity.PaymentOrderEntity
import dev.andre.nutritionist.recipe.persistence.outbox.PaymentOutbox
import dev.andre.nutritionist.recipe.persistence.repository.AccessGrantRepository
import dev.andre.nutritionist.recipe.persistence.repository.CoachSubscriptionRepository
import dev.andre.nutritionist.recipe.persistence.repository.MealPlanRepository
import dev.andre.nutritionist.recipe.persistence.repository.PaymentOrderRepository
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** Цены и комиссия, которые видит телефон. */
data class PaymentSettings(
    val enabled: Boolean,
    val testMode: Boolean,
    val commissionPercent: Int,
    val coachSubscriptionPriceMinor: Long,
    val currency: String,
)

/** Результат оплаты плана. */
data class PlanPurchase(
    val order: PaymentOrderEntity,
    val planTitle: String,
)

/** Подписка с вычисленным признаком доступа. */
data class CoachSubscriptionView(
    val subscription: CoachSubscriptionEntity?,
    val isActive: Boolean,
    val priceMinor: Long,
    val currency: String,
)

/**
 * Продажа планов тренера и подписка клиента на тренера.
 *
 * Каждый платёж проверяется [PaymentGateway] вне транзакции (сетевой вызов), затем в одной транзакции
 * сохраняются заказ, доступ и событие в outbox. Мутирующие вызовы требуют Idempotency-Key: повтор с тем же
 * ключом возвращает уже сохранённый результат, второй раз ничего не списывается.
 */
@Service
class CoachPaymentService(
    private val properties: PaymentProperties,
    private val orders: PaymentOrderRepository,
    private val subscriptions: CoachSubscriptionRepository,
    private val mealPlans: MealPlanRepository,
    private val grants: AccessGrantRepository,
    private val outbox: PaymentOutbox,
    private val gateways: ObjectProvider<PaymentGateway>,
    private val transactions: TransactionTemplate,
    private val clock: Clock,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun settings(): PaymentSettings =
        PaymentSettings(
            enabled = properties.enabled,
            testMode = properties.stubEnabled,
            commissionPercent = properties.commissionPercent,
            coachSubscriptionPriceMinor = properties.coachSubscriptionPriceMinor,
            currency = properties.currency,
        )

    /** Комиссия сервиса; дробная копейка остаётся тренеру. */
    fun commissionOf(amountMinor: Long): Long = (amountMinor * properties.commissionPercent) / PERCENT

    fun buyPlan(
        planId: UUID,
        provider: PaymentProvider,
        receipt: String,
        idempotencyKey: String,
        auth: AuthContext,
    ): PlanPurchase {
        val caller = auth.requireUserId()
        requirePayments()
        val key = validKey(idempotencyKey)
        validReceipt(receipt)
        val target = planId.toString()

        val plan =
            checkNotNull(
                transactions.execute {
                    val plan = mealPlans.findById(planId).orElseThrow { NoSuchElementException("Meal plan $planId not found") }
                    orders.findByUserIdAndIdempotencyKey(caller, key)?.let { known ->
                        require(known.kind == KIND_PLAN && known.targetId == target) { "Idempotency key already used for another payment" }
                        return@execute plan to known
                    }
                    if (plan.accessMode != PAID || plan.priceAmountMinor <= 0) {
                        throw CoachingStateException("This plan is not for sale")
                    }
                    val author = plan.authorId
                    if (author.isBlank()) throw CoachingStateException("This plan has no seller")
                    if (author == caller) throw CoachingStateException("You cannot buy your own plan")
                    plan to null
                },
            )
        plan.second?.let { return PlanPurchase(it, plan.first.title) }
        val seller = plan.first.authorId
        val amount = plan.first.priceAmountMinor

        val verified = gatewayFor(provider).verify(PurchaseReceipt(caller, receipt, PLAN_TARGET_TYPE, planId))
        require(verified.transactionId.isNotBlank()) { "The receipt has no transaction id" }

        val order =
            checkNotNull(
                transactions.execute {
                    replayOf(provider, verified, caller, KIND_PLAN, target)?.let { return@execute it }
                    val saved = saveOrder(caller, key, KIND_PLAN, target, seller, amount, provider, verified.transactionId)
                    openPlan(caller, planId)
                    publishOrder(saved)
                    saved
                },
            )
        return PlanPurchase(order, plan.first.title)
    }

    fun subscription(
        coachId: String,
        auth: AuthContext,
    ): CoachSubscriptionView {
        val caller = auth.requireUserId()
        val coach = validUser(coachId)
        val current = transactions.execute { subscriptions.findByClientIdAndCoachId(caller, coach) }
        return view(current)
    }

    fun subscribe(
        coachId: String,
        provider: PaymentProvider,
        receipt: String,
        idempotencyKey: String,
        auth: AuthContext,
    ): CoachSubscriptionView {
        val caller = auth.requireUserId()
        requirePayments()
        val coach = validUser(coachId)
        if (coach == caller) throw CoachingStateException("You cannot subscribe to yourself")
        val key = validKey(idempotencyKey)
        validReceipt(receipt)

        val (existing, replay) =
            checkNotNull(
                transactions.execute {
                    val known = orders.findByUserIdAndIdempotencyKey(caller, key)
                    if (known != null) {
                        require(known.kind == KIND_SUBSCRIPTION && known.targetId == coach) {
                            "Idempotency key already used for another payment"
                        }
                    }
                    subscriptions.findByClientIdAndCoachId(caller, coach) to (known != null)
                },
            )
        if (replay) return view(existing)

        val subscriptionId = existing?.id ?: UUID.randomUUID()
        val verified =
            gatewayFor(provider).verify(PurchaseReceipt(caller, receipt, SUBSCRIPTION_TARGET_TYPE, subscriptionId))
        require(verified.transactionId.isNotBlank()) { "The receipt has no transaction id" }

        val saved =
            transactions.execute {
                if (replayOf(provider, verified, caller, KIND_SUBSCRIPTION, coach) != null) {
                    return@execute subscriptions.findByClientIdAndCoachId(caller, coach)
                }
                val price = properties.coachSubscriptionPriceMinor
                val order = saveOrder(caller, key, KIND_SUBSCRIPTION, coach, coach, price, provider, verified.transactionId)
                val now = clock.instant()
                val subscription =
                    subscriptions.findByClientIdAndCoachId(caller, coach)
                        ?: CoachSubscriptionEntity(id = subscriptionId, clientId = caller, coachId = coach, createdAt = now)
                // Продление до конца срока не сокращает уже оплаченное время.
                val start = subscription.currentPeriodEnd.takeIf { subscription.isActive(now) } ?: now
                subscription.status = CoachSubscriptionEntity.ACTIVE
                subscription.autoRenew = true
                subscription.priceMinor = price
                subscription.currency = properties.currency
                subscription.provider = provider.name
                subscription.currentPeriodEnd = start.plus(properties.subscriptionPeriod)
                subscription.updatedAt = now
                val stored = subscriptions.save(subscription)
                publishOrder(order)
                stored
            }
        return view(saved)
    }

    fun setAutoRenew(
        coachId: String,
        autoRenew: Boolean,
        auth: AuthContext,
    ): CoachSubscriptionView {
        val caller = auth.requireUserId()
        val coach = validUser(coachId)
        val saved =
            transactions.execute {
                val subscription =
                    subscriptions.findByClientIdAndCoachId(caller, coach)
                        ?: throw NoSuchElementException("No subscription to this coach")
                if (autoRenew && !subscription.isActive(clock.instant())) {
                    throw CoachingStateException("The subscription has ended, pay to renew it")
                }
                if (subscription.autoRenew != autoRenew) {
                    subscription.autoRenew = autoRenew
                    subscription.updatedAt = clock.instant()
                    outbox.append(
                        aggregateType = "coach_subscription",
                        aggregateId = "${subscription.id}:${subscription.updatedAt.toEpochMilli()}",
                        partitionKey = subscription.id.toString(),
                        topic = PaymentOutbox.TOPIC_AUTO_RENEW_CHANGED,
                        fields = mapOf("subscriptionId" to subscription.id, "autoRenew" to autoRenew),
                    )
                }
                subscriptions.save(subscription)
            }
        return view(saved)
    }

    /** Для будущей проверки доступа тренера: есть ли у клиента оплаченная подписка. */
    fun hasActiveSubscription(
        clientId: String,
        coachId: String,
    ): Boolean = transactions.execute { subscriptions.findByClientIdAndCoachId(clientId, coachId)?.isActive(clock.instant()) } == true

    /**
     * Продлевает или закрывает подписки, срок которых вышел. Списание идёт вне транзакции; ключ продления
     * один на период, поэтому повтор после сбоя не спишет деньги дважды. Возвращает число обработанных подписок.
     */
    fun renewDue(limit: Int = RENEWAL_BATCH): Int {
        val now = clock.instant()
        val due =
            transactions
                .execute {
                    subscriptions.findByStatusAndCurrentPeriodEndLessThanEqualOrderByCurrentPeriodEnd(
                        CoachSubscriptionEntity.ACTIVE,
                        now,
                        PageRequest.of(0, limit),
                    )
                }.orEmpty()
        due.forEach { subscription ->
            try {
                renewOne(subscription, now)
            } catch (failure: Exception) {
                // Сбой шлюза: попробуем на следующем проходе, а после льготного срока подписка закроется.
                logger.warn("Subscription renewal failed: id={}, error={}", subscription.id, failure.javaClass.simpleName)
                if (Duration.between(subscription.currentPeriodEnd, now) > RENEWAL_GRACE) {
                    transactions.executeWithoutResult { expire(subscription.id, subscription.currentPeriodEnd, now) }
                }
            }
        }
        return due.size
    }

    private fun renewOne(
        subscription: CoachSubscriptionEntity,
        now: Instant,
    ) {
        val periodEnd = subscription.currentPeriodEnd
        if (!subscription.autoRenew) {
            transactions.executeWithoutResult { expire(subscription.id, periodEnd, now) }
            return
        }
        val key = "renew-${subscription.id}-${periodEnd.epochSecond}"
        val provider = PaymentProvider.valueOf(subscription.provider)
        val gateway =
            gateways
                .orderedStream()
                .filter { it.provider == provider }
                .findFirst()
                .orElse(null)
        val renewed =
            gateway?.renew(
                RenewalRequest(subscription.clientId, subscription.id, subscription.priceMinor, subscription.currency, key),
            )
        transactions.executeWithoutResult {
            if (renewed == null || renewed.transactionId.isBlank()) {
                expire(subscription.id, periodEnd, now)
                return@executeWithoutResult
            }
            val current = subscriptions.findById(subscription.id).orElse(null) ?: return@executeWithoutResult
            if (current.currentPeriodEnd != periodEnd || orders.findByUserIdAndIdempotencyKey(current.clientId, key) != null) {
                return@executeWithoutResult
            }
            val order =
                saveOrder(
                    current.clientId,
                    key,
                    KIND_SUBSCRIPTION,
                    current.coachId,
                    current.coachId,
                    current.priceMinor,
                    provider,
                    renewed.transactionId,
                )
            current.currentPeriodEnd = maxOf(periodEnd, now).plus(properties.subscriptionPeriod)
            current.updatedAt = now
            subscriptions.save(current)
            publishOrder(order)
        }
    }

    private fun expire(
        subscriptionId: UUID,
        periodEnd: Instant,
        now: Instant,
    ) {
        val current = subscriptions.findById(subscriptionId).orElse(null) ?: return
        if (current.status != CoachSubscriptionEntity.ACTIVE || current.currentPeriodEnd != periodEnd) return
        current.status = CoachSubscriptionEntity.EXPIRED
        current.autoRenew = false
        current.updatedAt = now
        subscriptions.save(current)
        outbox.append(
            aggregateType = "coach_subscription",
            aggregateId = "${current.id}:${periodEnd.epochSecond}",
            partitionKey = current.id.toString(),
            topic = PaymentOutbox.TOPIC_SUBSCRIPTION_EXPIRED,
            fields = mapOf("subscriptionId" to current.id, "clientId" to current.clientId, "coachId" to current.coachId),
        )
    }

    private fun saveOrder(
        userId: String,
        key: String,
        kind: String,
        target: String,
        seller: String,
        amount: Long,
        provider: PaymentProvider,
        transactionId: String,
    ): PaymentOrderEntity {
        val commission = commissionOf(amount)
        return orders.save(
            PaymentOrderEntity(
                userId = userId,
                idempotencyKey = key,
                kind = kind,
                targetId = target,
                sellerId = seller,
                amountMinor = amount,
                commissionMinor = commission,
                sellerAmountMinor = amount - commission,
                currency = properties.currency,
                provider = provider.name,
                transactionId = transactionId,
                status = SUCCEEDED,
                createdAt = clock.instant(),
            ),
        )
    }

    /** Тот же чек, присланный повторно с другим ключом, не создаёт второй заказ. */
    private fun replayOf(
        provider: PaymentProvider,
        verified: VerifiedPurchase,
        userId: String,
        kind: String,
        target: String,
    ): PaymentOrderEntity? {
        val known = orders.findByProviderAndTransactionId(provider.name, verified.transactionId) ?: return null
        if (known.userId != userId) throw SecurityException("This receipt belongs to another account")
        require(known.kind == kind && known.targetId == target) { "This receipt paid for something else" }
        return known
    }

    private fun openPlan(
        userId: String,
        planId: UUID,
    ) {
        val existing = grants.findByUserIdAndTargetTypeAndTargetId(userId, PLAN_TARGET_TYPE, planId)
        val grant = existing ?: AccessGrantEntity(userId = userId, targetType = PLAN_TARGET_TYPE, targetId = planId)
        grant.grantSource = EntitlementService.PURCHASE
        grant.grantedBy = null
        grant.expiresAt = null
        grants.save(grant)
    }

    private fun publishOrder(order: PaymentOrderEntity) {
        outbox.append(
            aggregateType = "payment_order",
            aggregateId = order.id.toString(),
            partitionKey = order.sellerId,
            topic = PaymentOutbox.TOPIC_ORDER_SUCCEEDED,
            fields =
                mapOf(
                    "orderId" to order.id,
                    "kind" to order.kind,
                    "targetId" to order.targetId,
                    "buyerId" to order.userId,
                    "sellerId" to order.sellerId,
                    "amountMinor" to order.amountMinor,
                    "commissionMinor" to order.commissionMinor,
                    "sellerAmountMinor" to order.sellerAmountMinor,
                    "currency" to order.currency,
                    "provider" to order.provider,
                ),
        )
    }

    private fun view(subscription: CoachSubscriptionEntity?): CoachSubscriptionView =
        CoachSubscriptionView(
            subscription = subscription,
            isActive = subscription?.isActive(clock.instant()) == true,
            priceMinor = subscription?.priceMinor ?: properties.coachSubscriptionPriceMinor,
            currency = subscription?.currency ?: properties.currency,
        )

    private fun gatewayFor(provider: PaymentProvider): PaymentGateway =
        gateways
            .orderedStream()
            .filter { it.provider == provider }
            .findFirst()
            .orElse(null)
            ?: throw CoachingStateException("Payments through ${provider.name} are not connected yet")

    private fun requirePayments() {
        if (!properties.enabled) throw CoachingStateException("Payments are not enabled yet")
    }

    private fun validKey(key: String): String {
        require(key.isNotBlank() && key.length <= MAX_KEY_LENGTH) { "Invalid idempotency-key" }
        return key
    }

    private fun validReceipt(receipt: String) {
        require(receipt.isNotBlank() && receipt.length <= MAX_RECEIPT_LENGTH) { "receipt is required" }
    }

    private fun validUser(userId: String): String {
        val trimmed = userId.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= MAX_USER_ID_LENGTH) { "coach_id must identify a user" }
        return trimmed
    }

    companion object {
        const val KIND_PLAN = "MEAL_PLAN"
        const val KIND_SUBSCRIPTION = "COACH_SUBSCRIPTION"
        const val PLAN_TARGET_TYPE = EntitlementService.MEAL_PLAN
        const val SUBSCRIPTION_TARGET_TYPE = "COACH_SUBSCRIPTION"
        private const val PAID = "PAID"
        private const val SUCCEEDED = "SUCCEEDED"
        private const val PERCENT = 100
        private const val RENEWAL_BATCH = 100
        private val RENEWAL_GRACE: Duration = Duration.ofDays(3)
        private const val MAX_KEY_LENGTH = 128
        private const val MAX_RECEIPT_LENGTH = 8192
        private const val MAX_USER_ID_LENGTH = 64
    }
}
