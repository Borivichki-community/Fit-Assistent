package dev.andre.nutritionist.data.remote

import dev.andre.nutritionist.domain.model.CoachSubscription
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PaymentReceipt
import dev.andre.nutritionist.domain.model.PaymentSettings
import dev.andre.nutritionist.domain.model.PlanPurchase
import dev.andre.nutritionist.domain.model.UserId

/** Оплата на сервере (recipe-ai-service). Ошибки приходят как [dev.andre.nutritionist.domain.error.DomainError]. */
interface PaymentRemoteDataSource {
    suspend fun settings(): Result<PaymentSettings>

    suspend fun buyPlan(planId: MealPlanTemplateId, receipt: PaymentReceipt, key: IdempotencyKey): Result<PlanPurchase>

    suspend fun subscription(coachId: UserId): Result<CoachSubscription>

    suspend fun subscribe(coachId: UserId, receipt: PaymentReceipt, key: IdempotencyKey): Result<CoachSubscription>

    suspend fun setAutoRenew(coachId: UserId, autoRenew: Boolean): Result<CoachSubscription>
}
