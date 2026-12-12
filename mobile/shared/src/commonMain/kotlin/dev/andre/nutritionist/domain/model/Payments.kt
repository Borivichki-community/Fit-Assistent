package dev.andre.nutritionist.domain.model

import kotlinx.datetime.Instant

/** Кто проводит оплату. TEST — заглушка без денег, работает только на сервере разработки. */
enum class PaymentProvider { TEST, YOOKASSA, GOOGLE_PLAY, RUSTORE }

/** Цены и комиссия сервиса с сервера. */
data class PaymentSettings(
    val isEnabled: Boolean,
    val isTestMode: Boolean,
    val commissionPercent: Int,
    val coachSubscriptionPrice: Money,
)

enum class CoachSubscriptionStatus { NONE, ACTIVE, EXPIRED }

/** Подписка клиента на тренера: доступ есть, пока [isActive]. */
data class CoachSubscription(
    val coachId: UserId,
    val status: CoachSubscriptionStatus,
    val isActive: Boolean,
    val autoRenew: Boolean,
    val price: Money,
    val periodEnd: Instant?,
)

/** Оплаченный план: сумма делится на комиссию сервиса и долю тренера. */
data class PlanPurchase(
    val planTitle: String,
    val amount: Money,
    val commission: Money,
    val sellerAmount: Money,
)

/** Что оплачивается в платёжном окне. */
sealed interface PaymentRequest {
    val amount: Money
    val description: String

    data class Plan(val planId: MealPlanTemplateId, override val amount: Money, override val description: String) : PaymentRequest

    data class CoachMonth(val coachId: UserId, override val amount: Money, override val description: String) : PaymentRequest
}

/** Токен или чек от платёжного SDK; сервер проверяет его у провайдера. */
data class PaymentReceipt(val provider: PaymentProvider, val token: String)
