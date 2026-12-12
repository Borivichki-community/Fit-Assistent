package dev.andre.nutritionist.recipe.domain.service

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/** Раз в несколько минут продлевает или закрывает подписки на тренеров, срок которых вышел. */
@Component
@ConditionalOnProperty(prefix = "recipe.payments", name = ["enabled"], havingValue = "true")
class SubscriptionRenewalJob(
    private val payments: CoachPaymentService,
) {
    @Scheduled(fixedDelayString = "\${recipe.payments.renewal-check-interval:PT10M}", initialDelayString = "PT1M")
    fun renew() {
        payments.renewDue()
    }
}
