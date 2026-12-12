package dev.andre.nutritionist.domain.payment

import dev.andre.nutritionist.domain.model.PaymentProvider
import dev.andre.nutritionist.domain.model.PaymentReceipt
import dev.andre.nutritionist.domain.model.PaymentRequest
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Заглушка платёжного окна: оплата «проходит» сразу, без денег и ключей.
 * Сервер принимает такие чеки только с включённой заглушкой шлюза (recipe.payments.stub-enabled).
 */
class TestPaymentLauncher : PaymentLauncher {
    @OptIn(ExperimentalUuidApi::class)
    override suspend fun pay(request: PaymentRequest): PaymentReceipt =
        PaymentReceipt(PaymentProvider.TEST, "test:${Uuid.random()}")
}
