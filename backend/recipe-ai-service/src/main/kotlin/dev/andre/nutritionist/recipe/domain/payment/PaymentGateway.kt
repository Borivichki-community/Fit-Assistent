package dev.andre.nutritionist.recipe.domain.payment

import java.time.Instant
import java.util.UUID

enum class PaymentProvider { RUSTORE, GOOGLE_PLAY, YOOKASSA }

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
}
