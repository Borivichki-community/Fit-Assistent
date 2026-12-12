package dev.andre.nutritionist.recipe.persistence.repository

import dev.andre.nutritionist.recipe.persistence.entity.PaymentOrderEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface PaymentOrderRepository : JpaRepository<PaymentOrderEntity, UUID> {
    fun findByUserIdAndIdempotencyKey(
        userId: String,
        idempotencyKey: String,
    ): PaymentOrderEntity?

    fun findByProviderAndTransactionId(
        provider: String,
        transactionId: String,
    ): PaymentOrderEntity?
}
