package dev.andre.nutritionist.domain.payment

import dev.andre.nutritionist.domain.model.PaymentReceipt
import dev.andre.nutritionist.domain.model.PaymentRequest

/**
 * Платёжное окно провайдера (ЮKassa SDK, RuStore Pay и т. п.).
 * Возвращает токен оплаты; деньги списывает сервер после проверки. Отказ пользователя — [PaymentCancelledException].
 */
interface PaymentLauncher {
    suspend fun pay(request: PaymentRequest): PaymentReceipt
}

class PaymentCancelledException : Exception("The payment was cancelled")
