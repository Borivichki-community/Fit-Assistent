package dev.andre.nutritionist.di

import dev.andre.nutritionist.data.repository.PaymentRepositoryImpl
import dev.andre.nutritionist.domain.payment.PaymentLauncher
import dev.andre.nutritionist.domain.payment.TestPaymentLauncher
import dev.andre.nutritionist.domain.repository.PaymentRepository
import dev.andre.nutritionist.presentation.payments.PaymentCommandsFlowHandler
import dev.andre.nutritionist.presentation.payments.PaymentUiStateMapper
import dev.andre.nutritionist.presentation.payments.PaymentUpdate
import dev.andre.nutritionist.presentation.payments.PaymentViewModel
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Продажа планов и подписка на тренера. Платёжное окно пока заглушка [TestPaymentLauncher]:
 * настоящий провайдер (ЮKassa SDK и т. п.) заменит этот биндинг, когда владелец его выберет.
 * Источник [dev.andre.nutritionist.data.remote.PaymentRemoteDataSource] объявляет платформа.
 */
val paymentModule: Module = module {
    single<PaymentLauncher> { TestPaymentLauncher() }
    single<PaymentRepository> { PaymentRepositoryImpl(remote = get()) }
    factory { PaymentUpdate() }
    factory { PaymentCommandsFlowHandler(repository = get(), launcher = get()) }
    factory { PaymentUiStateMapper() }
    factory { PaymentViewModel(update = get(), commandsFlowHandler = get(), uiStateMapper = get()) }
}
