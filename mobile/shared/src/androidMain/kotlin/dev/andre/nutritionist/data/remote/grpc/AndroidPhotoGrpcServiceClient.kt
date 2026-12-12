package dev.andre.nutritionist.data.remote.grpc

import com.google.protobuf.ByteString
import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PhotoTarget
import io.grpc.Channel
import io.grpc.MethodDescriptor
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import io.grpc.StatusException
import io.grpc.StatusRuntimeException

/**
 * Методы фотографий. Запросы устроены одинаково: идентификатор в первом поле и содержимое во втором,
 * поэтому сообщения передаются в виде уже закодированных байтов.
 */
class AndroidPhotoGrpcServiceClient(
    private val channel: Channel,
) : PhotoGrpcServiceClient {

    /** Ошибка приходит доменной, чтобы отсутствие связи отличалось от отказа сервера. */
    override suspend fun upload(target: PhotoTarget, content: ByteArray): String = try {
        send(target, content)
    } catch (e: StatusException) {
        throw mapped(target, e)
    } catch (e: StatusRuntimeException) {
        throw mapped(target, e)
    }

    /**
     * Сервер без упражнений отвечает UNIMPLEMENTED: для фото упражнения это как нет связи —
     * снимок остаётся на телефоне и уйдёт, когда сервер обновится.
     */
    private fun mapped(target: PhotoTarget, failure: Exception): Throwable {
        val unsupported = io.grpc.Status.fromThrowable(failure).code == io.grpc.Status.Code.UNIMPLEMENTED
        return if (unsupported && target is PhotoTarget.OfExercise) {
            dev.andre.nutritionist.domain.error.DomainError.NetworkUnavailable("exercise photos are not supported by the server", failure)
        } else {
            GrpcErrorMapper.map(failure)
        }
    }

    private suspend fun send(target: PhotoTarget, content: ByteArray): String = when (target) {
        is PhotoTarget.OfProduct -> {
            val response = channel.unaryCall(setProductImage, PhotoWire.uploadRequest(target.id.raw, content))
            ProductItemMarshallerHelper.fromByteArray(PhotoWire.bytesField(response, 1)).imageId
        }

        is PhotoTarget.OfRecipe -> {
            val response = channel.unaryCall(setRecipeImage, PhotoWire.uploadRequest(target.id.raw, content))
            RecipeCatalogWireCodec.recipeFromBytes(PhotoWire.bytesField(response, 1)).imageId
        }

        is PhotoTarget.OfExercise -> {
            val response = channel.unaryCall(setExerciseImage, PhotoWire.uploadRequest(target.id.raw, content))
            ExerciseWire.exerciseResponse(response).imageId?.raw.orEmpty()
        }

        is PhotoTarget.OfUser -> {
            val response = channel.unaryCall(setAvatar, PhotoWire.avatarRequest(content))
            ProfileMarshaller.parse(ByteArrayInputStream(response)).avatarImageId
        }
    }

    override suspend fun download(ref: PhotoRef): ByteArray {
        val method = when (ref.kind) {
            PhotoKind.PRODUCT -> getProductImage
            PhotoKind.RECIPE -> getRecipeImage
            PhotoKind.AVATAR -> getAvatar
            PhotoKind.PROGRESS -> getProgressPhoto
            PhotoKind.EXERCISE -> getExerciseImage
        }
        return PhotoWire.bytesField(channel.unaryCall(method, PhotoWire.downloadRequest(ref.id.raw)), 1)
    }

    private companion object {
        const val CATALOG = "nutritionist.catalog.v1.CatalogService"
        const val RECIPES = "com.budgetntr.recipe.v1.RecipeAiService"
        const val PROFILES = "com.budgetntr.profile.v1.ProfileService"

        val setProductImage = rawMethod(CATALOG, "SetProductImage")
        val getProductImage = rawMethod(CATALOG, "GetProductImage")
        val setRecipeImage = rawMethod(RECIPES, "SetRecipeImage")
        val getRecipeImage = rawMethod(RECIPES, "GetRecipeImage")
        val setAvatar = rawMethod(PROFILES, "SetAvatar")
        val getAvatar = rawMethod(PROFILES, "GetAvatar")
        val getProgressPhoto = rawMethod(RECIPES, "GetProgressPhoto")
        val setExerciseImage = rawMethod(RECIPES, "SetExerciseImage")
        val getExerciseImage = rawMethod(RECIPES, "GetExerciseImage")

        fun rawMethod(service: String, name: String): MethodDescriptor<ByteArray, ByteArray> =
            MethodDescriptor.newBuilder<ByteArray, ByteArray>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName(service, name))
                .setRequestMarshaller(RawMarshaller)
                .setResponseMarshaller(RawMarshaller)
                .build()
    }

    private object RawMarshaller : MethodDescriptor.Marshaller<ByteArray> {
        override fun stream(value: ByteArray): InputStream = ByteArrayInputStream(value)

        override fun parse(stream: InputStream): ByteArray = stream.readBytes()
    }
}

/** Кодирование сообщений фотографий в формате Protobuf. */
internal object PhotoWire {

    fun uploadRequest(ownerId: String, content: ByteArray): ByteArray = encode { output ->
        output.writeString(1, ownerId)
        if (content.isNotEmpty()) output.writeBytes(2, ByteString.copyFrom(content))
    }

    fun avatarRequest(content: ByteArray): ByteArray = encode { output ->
        if (content.isNotEmpty()) output.writeBytes(1, ByteString.copyFrom(content))
    }

    fun downloadRequest(imageId: String): ByteArray = encode { output -> output.writeString(1, imageId) }

    /** Значение поля с длиной (строка, байты или вложенное сообщение); пустой массив, если поля нет. */
    fun bytesField(message: ByteArray, number: Int): ByteArray {
        val input = CodedInputStream.newInstance(message)
        var value = ByteArray(0) // mutable by design: последнее значение поля при разборе
        while (true) {
            val tag = input.readTag()
            if (tag == 0) break
            if (tag == (number shl 3 or 2)) value = input.readByteArray() else input.skipField(tag)
        }
        return value
    }

    private inline fun encode(write: (CodedOutputStream) -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        val output = CodedOutputStream.newInstance(bytes)
        write(output)
        output.flush()
        return bytes.toByteArray()
    }
}
