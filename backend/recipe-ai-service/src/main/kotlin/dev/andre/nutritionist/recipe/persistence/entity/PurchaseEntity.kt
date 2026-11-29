package dev.andre.nutritionist.recipe.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** Проверенный платёж. Пара «магазин + номер транзакции» не даёт использовать один чек дважды. */
@Entity
@Table(name = "purchases")
class PurchaseEntity(
    @Id
    @Column(name = "id", nullable = false)
    val id: UUID = UUID.randomUUID(),
    @Column(name = "provider", nullable = false, length = 32)
    var provider: String = "",
    @Column(name = "transaction_id", nullable = false, length = 255)
    var transactionId: String = "",
    @Column(name = "user_id", nullable = false, length = 64)
    var userId: String = "",
    @Column(name = "target_type", nullable = false, length = 32)
    var targetType: String = "",
    @Column(name = "target_id", nullable = false)
    var targetId: UUID = UUID.randomUUID(),
    @Column(name = "expires_at")
    var expiresAt: Instant? = null,
    @Column(name = "created_at", nullable = false)
    var createdAt: Instant = Instant.now(),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PurchaseEntity) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
