package dev.andre.nutritionist.data.remote.grpc

import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PhotoTarget

/** Методы фотографий трёх сервисов: каталога, рецептов и профилей. */
interface PhotoGrpcServiceClient {
    /** Возвращает идентификатор фото после изменения; пустую строку, если фото удалено. */
    suspend fun upload(target: PhotoTarget, content: ByteArray): String

    suspend fun download(ref: PhotoRef): ByteArray
}
