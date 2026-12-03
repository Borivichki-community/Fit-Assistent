package dev.andre.nutritionist.data.remote.grpc

import java.util.concurrent.TimeUnit
import dev.andre.nutritionist.data.remote.grpc.interceptor.AuthClientInterceptor
import dev.andre.nutritionist.data.remote.grpc.interceptor.TraceparentClientInterceptor
import dev.andre.nutritionist.data.remote.grpc.interceptors.UnifiedGrpcClientInterceptor
import io.grpc.ManagedChannel
import io.grpc.ManagedChannelBuilder

object GrpcClientFactory {

    private const val KEEP_ALIVE_SECONDS = 30L
    private const val KEEP_ALIVE_TIMEOUT_SECONDS = 10L

    fun createManagedChannel(
        host: String,
        port: Int,
        authInterceptor: AuthClientInterceptor,
        traceInterceptor: TraceparentClientInterceptor,
    ): ManagedChannel {
        return ManagedChannelBuilder
            .forAddress(host, port)
            .usePlaintext()
            .intercept(authInterceptor, traceInterceptor)
            .build()
    }

    fun createManagedChannel(
        host: String,
        port: Int,
        unifiedInterceptor: UnifiedGrpcClientInterceptor,
        tls: Boolean = false,
    ): ManagedChannel {
        return ManagedChannelBuilder
            .forAddress(host, port)
            .apply { if (!tls) usePlaintext() }
            .intercept(unifiedInterceptor)
            // Соединение, переставшее отвечать (смена Wi-Fi на мобильную сеть), закрывается, а не копит
            // запросы до их крайнего срока.
            .keepAliveTime(KEEP_ALIVE_SECONDS, TimeUnit.SECONDS)
            .keepAliveTimeout(KEEP_ALIVE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }
}
