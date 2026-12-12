package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.CoachSubscription
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PaymentReceipt
import dev.andre.nutritionist.domain.model.PaymentSettings
import dev.andre.nutritionist.domain.model.PlanPurchase
import dev.andre.nutritionist.domain.model.UserId

/** Покупка планов и подписка на тренера. Оплата всегда идёт через сервер: без сети её нет. */
interface PaymentRepository {
    suspend fun settings(): Result<PaymentSettings>

    suspend fun buyPlan(planId: MealPlanTemplateId, receipt: PaymentReceipt, key: IdempotencyKey): Result<PlanPurchase>

    suspend fun subscription(coachId: UserId): Result<CoachSubscription>

    suspend fun subscribe(coachId: UserId, receipt: PaymentReceipt, key: IdempotencyKey): Result<CoachSubscription>

    suspend fun setAutoRenew(coachId: UserId, autoRenew: Boolean): Result<CoachSubscription>
}
