package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.domain.payment.PaymentGateway
import dev.andre.nutritionist.recipe.domain.payment.PaymentProvider
import dev.andre.nutritionist.recipe.domain.payment.PurchaseReceipt
import dev.andre.nutritionist.recipe.domain.payment.VerifiedPurchase
import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import dev.andre.nutritionist.recipe.persistence.entity.AccessGrantEntity
import dev.andre.nutritionist.recipe.persistence.entity.PurchaseEntity
import dev.andre.nutritionist.recipe.persistence.repository.AccessGrantRepository
import dev.andre.nutritionist.recipe.persistence.repository.MealPlanRepository
import dev.andre.nutritionist.recipe.persistence.repository.PurchaseRepository
import dev.andre.nutritionist.recipe.persistence.repository.RecipeRepository
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.util.UUID

/** Доступ с названием того, что он открывает. */
data class Entitlement(
    val grant: AccessGrantEntity,
    val title: String,
    val isActive: Boolean,
)

/**
 * Права доступа к платным и закрытым материалам.
 *
 * Автор может лично открыть доступ к своему материалу. Покупки и подписки появляются только после проверки чека.
 */
@Service
class EntitlementService(
    private val grants: AccessGrantRepository,
    private val mealPlans: MealPlanRepository,
    private val recipes: RecipeRepository,
    private val purchases: PurchaseRepository,
    private val gateways: ObjectProvider<PaymentGateway>,
    private val transactions: TransactionTemplate,
) {
    @Transactional
    fun grant(
        targetUserId: String,
        targetType: String,
        targetId: UUID,
        grantSource: String,
        expiresAt: Instant?,
        auth: AuthContext,
    ): AccessGrantEntity {
        val caller = auth.requireUserId()
        require(targetUserId.isNotBlank() && targetUserId.length <= MAX_USER_ID_LENGTH) { "targetUserId must identify a user" }
        val type = normalizeType(targetType)
        val source = grantSource.uppercase().removePrefix("GRANT_SOURCE_")
        require(source in SOURCES) { "grant_source must be COACH_GRANT, PURCHASE or SUBSCRIPTION" }
        val authorId = authorOf(type, targetId)
        if (!auth.isAdmin) {
            if (source != COACH_GRANT) throw SecurityException("Paid access is opened only by a verified payment")
            if (authorId != caller) throw SecurityException("Only the author can grant access")
        }

        val existing = grants.findByUserIdAndTargetTypeAndTargetId(targetUserId, type, targetId)
        // Личная выдача не заменяет действующую оплату: иначе отзыв выдачи отнял бы купленное.
        if (existing != null && source == COACH_GRANT && existing.grantSource != COACH_GRANT && existing.isActive()) {
            return existing
        }
        return upsert(existing, targetUserId, type, targetId, source, caller, expiresAt)
    }

    @Transactional
    fun revoke(
        grantId: UUID,
        auth: AuthContext,
    ): Boolean {
        val caller = auth.requireUserId()
        val grant = grants.findById(grantId).orElseThrow { NoSuchElementException("Access grant with id $grantId not found") }
        if (grant.grantedBy != caller && grant.userId != caller && !auth.isAdmin) {
            throw SecurityException("Not authorized to revoke this access grant")
        }
        grants.delete(grant)
        return true
    }

    @Transactional(readOnly = true)
    fun listMine(auth: AuthContext): List<Entitlement> {
        val mine = grants.findByUserId(auth.requireUserId()).sortedByDescending { it.createdAt }
        val planTitles =
            mealPlans.findAllById(mine.filter { it.targetType == MEAL_PLAN }.map { it.targetId }).associate { it.id to it.title }
        val recipeTitles =
            recipes.findAllById(mine.filter { it.targetType == RECIPE }.map { it.targetId }).associate { it.id to it.title }
        return mine.map {
            Entitlement(it, (planTitles[it.targetId] ?: recipeTitles[it.targetId]).orEmpty(), it.isActive())
        }
    }

    /** Проверяет чек вне транзакции и открывает оплаченный доступ. Повтор того же чека безвреден. */
    fun activatePurchase(
        provider: PaymentProvider,
        receipt: String,
        targetType: String,
        targetId: UUID,
        auth: AuthContext,
    ): AccessGrantEntity {
        val caller = auth.requireUserId()
        require(receipt.isNotBlank() && receipt.length <= MAX_RECEIPT_LENGTH) { "receipt is required" }
        val type = normalizeType(targetType)
        val gateway =
            gateways
                .orderedStream()
                .filter { it.provider == provider }
                .findFirst()
                .orElse(null)
                ?: throw CoachingStateException("Payments through ${provider.name} are not connected yet")
        transactions.executeWithoutResult { authorOf(type, targetId) }
        val verified = gateway.verify(PurchaseReceipt(caller, receipt, type, targetId))
        require(verified.transactionId.isNotBlank()) { "The receipt has no transaction id" }
        require(!verified.isSubscription || verified.expiresAt != null) { "A subscription must have an end date" }
        return checkNotNull(transactions.execute { record(provider, verified, caller, type, targetId) })
    }

    private fun record(
        provider: PaymentProvider,
        verified: VerifiedPurchase,
        userId: String,
        type: String,
        targetId: UUID,
    ): AccessGrantEntity {
        val known = purchases.findByProviderAndTransactionId(provider.name, verified.transactionId)
        val existing = grants.findByUserIdAndTargetTypeAndTargetId(userId, type, targetId)
        if (known != null) {
            if (known.userId != userId) throw SecurityException("This receipt belongs to another account")
            require(known.targetType == type && known.targetId == targetId) { "This receipt paid for something else" }
            // Повтор возвращает то, что есть; отозванный возврат платежа повтором не восстанавливается.
            return existing ?: throw CoachingStateException("Access for this payment has been revoked")
        }
        purchases.save(
            PurchaseEntity(
                provider = provider.name,
                transactionId = verified.transactionId,
                userId = userId,
                targetType = type,
                targetId = targetId,
                expiresAt = verified.expiresAt,
            ),
        )
        val source = if (verified.isSubscription) SUBSCRIPTION else PURCHASE
        // Бессрочная покупка не укорачивается, а продление подписки не сокращает уже оплаченный срок.
        if (existing != null && existing.grantSource != COACH_GRANT) {
            val current = existing.expiresAt
            val next = verified.expiresAt
            if (current == null || (next != null && current.isAfter(next))) return existing
        }
        return upsert(existing, userId, type, targetId, source, null, verified.expiresAt)
    }

    private fun upsert(
        existing: AccessGrantEntity?,
        userId: String,
        type: String,
        targetId: UUID,
        source: String,
        grantedBy: String?,
        expiresAt: Instant?,
    ): AccessGrantEntity {
        val grant = existing ?: AccessGrantEntity(userId = userId, targetType = type, targetId = targetId)
        grant.grantSource = source
        grant.grantedBy = grantedBy
        grant.expiresAt = expiresAt
        return grants.save(grant)
    }

    private fun normalizeType(targetType: String): String {
        val type = targetType.trim().uppercase()
        require(type == MEAL_PLAN || type == RECIPE) { "target_type must be MEAL_PLAN or RECIPE" }
        return type
    }

    private fun authorOf(
        type: String,
        targetId: UUID,
    ): String? =
        if (type == MEAL_PLAN) {
            mealPlans.findById(targetId).orElseThrow { NoSuchElementException("Meal plan $targetId not found") }.authorId
        } else {
            recipes.findById(targetId).orElseThrow { NoSuchElementException("Recipe $targetId not found") }.authorId
        }

    companion object {
        const val COACH_GRANT = "COACH_GRANT"
        const val PURCHASE = "PURCHASE"
        const val SUBSCRIPTION = "SUBSCRIPTION"
        const val MEAL_PLAN = "MEAL_PLAN"
        const val RECIPE = "RECIPE"
        private val SOURCES = setOf(COACH_GRANT, PURCHASE, SUBSCRIPTION)
        private const val MAX_USER_ID_LENGTH = 64
        private const val MAX_RECEIPT_LENGTH = 8192
    }
}

internal fun AccessGrantEntity.isActive(now: Instant = Instant.now()): Boolean = expiresAt?.isAfter(now) ?: true
