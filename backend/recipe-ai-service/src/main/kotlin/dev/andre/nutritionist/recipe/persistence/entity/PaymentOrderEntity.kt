package dev.andre.nutritionist.recipe.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** Оплата плана или периода подписки. Сумма делится на комиссию сервиса и долю тренера в момент оплаты. */
@Entity
@Table(name = "payment_orders")
class PaymentOrderEntity(
    @Id
    @Column(name = "id", nullable = false)
    val id: UUID = UUID.randomUUID(),
    @Column(name = "user_id", nullable = false, length = 64)
    var userId: String = "",
    @Column(name = "idempotency_key", nullable = false, length = 128)
    var idempotencyKey: String = "",
    @Column(name = "kind", nullable = false, length = 32)
    var kind: String = "",
    @Column(name = "target_id", nullable = false, length = 64)
    var targetId: String = "",
    @Column(name = "seller_id", nullable = false, length = 64)
    var sellerId: String = "",
    @Column(name = "amount_minor", nullable = false)
    var amountMinor: Long = 0,
    @Column(name = "commission_minor", nullable = false)
    var commissionMinor: Long = 0,
    @Column(name = "seller_amount_minor", nullable = false)
    var sellerAmountMinor: Long = 0,
    @Column(name = "currency", nullable = false, length = 3)
    var currency: String = "RUB",
    @Column(name = "provider", nullable = false, length = 32)
    var provider: String = "",
    @Column(name = "transaction_id", nullable = false, length = 255)
    var transactionId: String = "",
    @Column(name = "status", nullable = false, length = 16)
    var status: String = "SUCCEEDED",
    @Column(name = "created_at", nullable = false)
    var createdAt: Instant = Instant.now(),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PaymentOrderEntity) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
