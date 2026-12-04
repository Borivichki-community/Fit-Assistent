package dev.andre.nutritionist.data.remote.grpc

import com.google.protobuf.ByteString
import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import io.grpc.Channel
import io.grpc.MethodDescriptor
import io.grpc.StatusException
import io.grpc.StatusRuntimeException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

class AndroidProgressPhotoGrpcServiceClient(
    private val channel: Channel,
) : ProgressPhotoGrpcServiceClient {

    override suspend fun add(photo: ProgressPhotoProto, content: ByteArray) {
        call(addMethod, ProgressPhotoWire.addRequest(photo, content))
    }

    override suspend fun list(userId: String): ProgressAlbumProto =
        ProgressPhotoWire.album(call(listMethod, ProgressPhotoWire.text(userId)))

    override suspend fun delete(id: String) {
        call(deleteMethod, ProgressPhotoWire.text(id))
    }

    override suspend fun setSharing(shared: Boolean) {
        call(sharingMethod, ProgressPhotoWire.flag(shared))
    }

    private suspend fun call(method: MethodDescriptor<ByteArray, ByteArray>, request: ByteArray): ByteArray = try {
        channel.unaryCall(method, request)
    } catch (e: StatusException) {
        throw GrpcErrorMapper.map(e)
    } catch (e: StatusRuntimeException) {
        throw GrpcErrorMapper.map(e)
    }

    private companion object {
        val addMethod = method("AddProgressPhoto")
        val listMethod = method("ListProgressPhotos")
        val deleteMethod = method("DeleteProgressPhoto")
        val sharingMethod = method("SetProgressPhotoSharing")

        fun method(name: String): MethodDescriptor<ByteArray, ByteArray> =
            MethodDescriptor.newBuilder<ByteArray, ByteArray>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName("com.budgetntr.recipe.v1.RecipeAiService", name))
                .setRequestMarshaller(Bytes)
                .setResponseMarshaller(Bytes)
                .build()
    }

    private object Bytes : MethodDescriptor.Marshaller<ByteArray> {
        override fun stream(value: ByteArray): InputStream = ByteArrayInputStream(value)

        override fun parse(stream: InputStream): ByteArray = stream.readBytes()
    }
}

/** Сообщения фото прогресса в формате Protobuf. */
internal object ProgressPhotoWire {

    fun addRequest(photo: ProgressPhotoProto, content: ByteArray): ByteArray = encode { output ->
        output.writeString(1, photo.id)
        output.writeString(2, photo.day)
        output.writeEnum(3, photo.pose)
        output.writeBytes(4, ByteString.copyFrom(content))
    }

    /** Запрос из одной строки в первом поле; пустая не передаётся. */
    fun text(value: String): ByteArray = encode { output -> if (value.isNotEmpty()) output.writeString(1, value) }

    fun flag(value: Boolean): ByteArray = encode { output -> if (value) output.writeBool(1, true) }

    fun album(bytes: ByteArray): ProgressAlbumProto {
        val photos = mutableListOf<ProgressPhotoProto>()
        var shared = false // mutable by design: последнее значение поля при разборе
        fields(bytes) { input, tag ->
            when (tag) {
                (1 shl 3 or 2) -> photos.add(photo(input.readByteArray()))
                (2 shl 3 or 0) -> shared = input.readBool()
                else -> input.skipField(tag)
            }
        }
        return ProgressAlbumProto(photos.toList(), shared)
    }

    private fun photo(bytes: ByteArray): ProgressPhotoProto {
        var photo = ProgressPhotoProto() // mutable by design: собирается по полям
        fields(bytes) { input, tag ->
            when (tag) {
                (1 shl 3 or 2) -> photo = photo.copy(id = input.readString())
                (2 shl 3 or 2) -> photo = photo.copy(day = input.readString())
                (3 shl 3 or 0) -> photo = photo.copy(pose = input.readEnum())
                else -> input.skipField(tag)
            }
        }
        return photo
    }

    private inline fun fields(bytes: ByteArray, read: (CodedInputStream, Int) -> Unit) {
        val input = CodedInputStream.newInstance(bytes)
        while (true) {
            val tag = input.readTag()
            if (tag == 0) break
            read(input, tag)
        }
    }

    private inline fun encode(write: (CodedOutputStream) -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        val output = CodedOutputStream.newInstance(bytes)
        write(output)
        output.flush()
        return bytes.toByteArray()
    }
}
