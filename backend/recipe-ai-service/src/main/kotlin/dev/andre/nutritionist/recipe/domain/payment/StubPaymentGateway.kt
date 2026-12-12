package dev.andre.nutritionist.recipe.domain.payment

import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Заглушка платёжного шлюза: оплата «проходит» без денег.
 *
 * Принимает только чеки вида `test:<что угодно>`, которые выдаёт тестовая заглушка на телефоне.
 * Номер транзакции выводится из чека, поэтому повтор того же чека даёт ту же транзакцию.
 * Бин создаётся только при `recipe.payments.stub-enabled=true` (см. PaymentConfiguration); на боевом сервере выключен.
 */
class StubPaymentGateway(
    private val subscriptionPeriodDays: Long = 30,
    private val now: () -> Instant = Instant::now,
) : PaymentGateway {
    override val provider: PaymentProvider = PaymentProvider.TEST

    override fun verify(receipt: PurchaseReceipt): VerifiedPurchase {
        require(receipt.receipt.startsWith(TEST_PREFIX) && receipt.receipt.length > TEST_PREFIX.length) {
            "The test gateway accepts only test receipts"
        }
        // Чек «test:decline» имитирует отказ банка — так проверяется ветка ошибки на телефоне.
        require(receipt.receipt != DECLINED) { "The payment was declined" }
        val subscription = receipt.targetType == COACH_SUBSCRIPTION
        return VerifiedPurchase(
            transactionId = "stub-${receipt.receipt.removePrefix(TEST_PREFIX)}",
            isSubscription = subscription,
            expiresAt = if (subscription) now().plus(subscriptionPeriodDays, ChronoUnit.DAYS) else null,
        )
    }

    override fun renew(request: RenewalRequest): VerifiedPurchase =
        VerifiedPurchase(
            transactionId = "stub-${request.idempotencyKey}",
            isSubscription = true,
            expiresAt = null,
        )

    companion object {
        const val TEST_PREFIX = "test:"
        const val DECLINED = "test:decline"
        const val COACH_SUBSCRIPTION = "COACH_SUBSCRIPTION"
    }
}
