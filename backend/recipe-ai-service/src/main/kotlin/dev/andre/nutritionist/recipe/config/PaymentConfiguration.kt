package dev.andre.nutritionist.recipe.config

import dev.andre.nutritionist.recipe.domain.payment.PaymentGateway
import dev.andre.nutritionist.recipe.domain.payment.StubPaymentGateway
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PaymentProperties::class)
class PaymentConfiguration {
    /** Реальный провайдер (ЮKassa, Т-Касса, RuStore) подключается отдельным бином PaymentGateway. */
    @Bean
    @ConditionalOnProperty(prefix = "recipe.payments", name = ["stub-enabled"], havingValue = "true")
    fun stubPaymentGateway(properties: PaymentProperties): PaymentGateway =
        StubPaymentGateway(subscriptionPeriodDays = properties.subscriptionPeriod.toDays())
}
