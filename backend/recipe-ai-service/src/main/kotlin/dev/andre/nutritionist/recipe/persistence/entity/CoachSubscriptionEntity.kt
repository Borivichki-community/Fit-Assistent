package dev.andre.nutritionist.recipe.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.Version
import java.time.Instant
import java.util.UUID

/** Подписка клиента на тренера. Доступ есть, пока статус ACTIVE и оплаченный период не закончился. */
@Entity
@Table(name = "coach_subscriptions")
class CoachSubscriptionEntity(
    @Id
    @Column(name = "id", nullable = false)
    val id: UUID = UUID.randomUUID(),
    @Column(name = "client_id", nullable = false, length = 64)
    var clientId: String = "",
    @Column(name = "coach_id", nullable = false, length = 64)
    var coachId: String = "",
    @Column(name = "status", nullable = false, length = 16)
    var status: String = ACTIVE,
    @Column(name = "auto_renew", nullable = false)
    var autoRenew: Boolean = true,
    @Column(name = "price_minor", nullable = false)
    var priceMinor: Long = 0,
    @Column(name = "currency", nullable = false, length = 3)
    var currency: String = "RUB",
    @Column(name = "provider", nullable = false, length = 32)
    var provider: String = "",
    @Column(name = "current_period_end", nullable = false)
    var currentPeriodEnd: Instant = Instant.now(),
    @Column(name = "created_at", nullable = false)
    var createdAt: Instant = Instant.now(),
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),
    @Version
    @Column(name = "version", nullable = false)
    var version: Long = 0,
) {
    fun isActive(now: Instant): Boolean = status == ACTIVE && currentPeriodEnd.isAfter(now)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CoachSubscriptionEntity) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()

    companion object {
        const val ACTIVE = "ACTIVE"
        const val EXPIRED = "EXPIRED"
    }
}
