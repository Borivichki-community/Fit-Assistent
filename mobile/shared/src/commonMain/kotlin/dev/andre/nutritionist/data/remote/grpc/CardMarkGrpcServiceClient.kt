package dev.andre.nutritionist.data.remote.grpc

import dev.andre.nutritionist.data.local.PendingCardMark

/** Методы отметок каталога и сервиса рецептов. */
interface CardMarkGrpcServiceClient {
    suspend fun send(mark: PendingCardMark)
}
