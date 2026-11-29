package dev.andre.nutritionist.recipe.persistence.repository

import dev.andre.nutritionist.recipe.persistence.entity.PurchaseEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface PurchaseRepository : JpaRepository<PurchaseEntity, UUID> {
    fun findByProviderAndTransactionId(
        provider: String,
        transactionId: String,
    ): PurchaseEntity?
}
