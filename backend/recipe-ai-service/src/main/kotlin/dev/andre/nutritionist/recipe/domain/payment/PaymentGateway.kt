package dev.andre.nutritionist.recipe.domain.payment

import java.time.Instant
import java.util.UUID

/** TEST — заглушка для разработки, включается только свойством recipe.payments.stub-enabled. */
enum class PaymentProvider { RUSTORE, GOOGLE_PLAY, YOOKASSA, TEST }

/** Чек, присланный приложением после оплаты. */
data class PurchaseReceipt(
    val userId: String,
    val receipt: String,
    val targetType: String,
    val targetId: UUID,
)

/** Платёж, подтверждённый магазином. У подписки обязательно задан срок. */
data class VerifiedPurchase(
    val transactionId: String,
    val isSubscription: Boolean,
    val expiresAt: Instant?,
)

/**
 * Точка подключения оплаты (RuStore, Google Play, ЮKassa).
 *
 * Чтобы подключить магазин, достаточно объявить Spring-бин с этой реализацией. [verify] ходит во внешний сервис,
 * поэтому вызывается вне транзакции; реализация сама отвечает за тайм-ауты, circuit breaker и проверку того,
 * что чек оплачивает именно запрошенный товар этим пользователем. Отклонённый чек — [IllegalArgumentException].
 */
interface PaymentGateway {
    val provider: PaymentProvider

    fun verify(receipt: PurchaseReceipt): VerifiedPurchase

    /**
     * Продление подписки без участия человека: списание сохранённым способом оплаты (автоплатёж ЮKassa,
     * рекуррент Т-Кассы). Магазины, которые продлевают сами (Google Play, RuStore), присылают уведомление,
     * и для них метод не нужен. null — списать не удалось, подписка заканчивается.
     */
    fun renew(request: RenewalRequest): VerifiedPurchase? = null
}

/** Что продлеваем: [idempotencyKey] один на период, повтор не спишет деньги второй раз. */
data class RenewalRequest(
    val userId: String,
    val subscriptionId: UUID,
    val amountMinor: Long,
    val currency: String,
    val idempotencyKey: String,
)
