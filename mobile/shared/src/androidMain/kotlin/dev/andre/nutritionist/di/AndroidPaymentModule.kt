package dev.andre.nutritionist.di

import dev.andre.nutritionist.data.remote.PaymentRemoteDataSource
import dev.andre.nutritionist.data.remote.grpc.AndroidPaymentRemoteDataSource
import org.koin.dsl.module

/** Оплата на сервере через тот же gRPC-канал, что и остальные методы recipe-ai-service. */
val androidPaymentModule = module {
    single<PaymentRemoteDataSource> { AndroidPaymentRemoteDataSource(channel = get(), dispatchers = get()) }
}
