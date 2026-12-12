package dev.andre.nutritionist.recipe.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * Настройки продажи планов и подписок на тренера.
 *
 * [enabled] выключен по умолчанию: пока владелец не выбрал провайдера, RPC оплаты отвечают FAILED_PRECONDITION.
 * [stubEnabled] включает заглушку шлюза (провайдер TEST) — только для разработки и тестов.
 */
@ConfigurationProperties("recipe.payments")
class PaymentProperties(
    val enabled: Boolean = false,
    val stubEnabled: Boolean = false,
    /** Комиссия сервиса в процентах от цены; остальное — доля тренера. */
    val commissionPercent: Int = 15,
    /** Подписка на тренера в копейках: 99 ₽. */
    val coachSubscriptionPriceMinor: Long = 9_900,
    val currency: String = "RUB",
    val subscriptionPeriod: Duration = Duration.ofDays(30),
    /** Как часто проверять подписки, срок которых закончился. */
    val renewalCheckInterval: Duration = Duration.ofMinutes(10),
) {
    init {
        require(commissionPercent in 0..100) { "commission-percent must be within 0..100" }
        require(coachSubscriptionPriceMinor > 0) { "coach-subscription-price-minor must be positive" }
        require(currency.length == 3) { "currency must be an ISO 4217 code" }
        require(!subscriptionPeriod.isNegative && !subscriptionPeriod.isZero) { "subscription-period must be positive" }
    }
}
