package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.recipe.v1.ListProgressRequest
import com.budgetntr.proto.recipe.v1.ListProgressResponse
import com.budgetntr.proto.recipe.v1.ProgressEntryProto
import com.budgetntr.proto.recipe.v1.SaveProgressEntryRequest
import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import io.grpc.ManagedChannel
import io.grpc.MethodDescriptor
import io.grpc.StatusException
import io.grpc.StatusRuntimeException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

class AndroidProgressGrpcServiceClient(
    private val channel: ManagedChannel,
) : ProgressGrpcServiceClient {

    override suspend fun save(request: SaveProgressEntryRequest) {
        // В ответе те же замеры: приложению они не нужны.
        call { channel.unaryCall(saveMethod, request) }
    }

    override suspend fun list(request: ListProgressRequest): ListProgressResponse =
        call { channel.unaryCall(listMethod, request) }

    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (e: StatusException) {
        throw GrpcErrorMapper.map(e)
    } catch (e: StatusRuntimeException) {
        throw GrpcErrorMapper.map(e)
    }

    internal companion object {
        private const val SERVICE = "com.budgetntr.recipe.v1.RecipeAiService"

        val saveRequestMarshaller = object : MethodDescriptor.Marshaller<SaveProgressEntryRequest> {
            override fun stream(value: SaveProgressEntryRequest): InputStream =
                ByteArrayInputStream(bytes { writeByteArray(1, entryBytes(value.entry)) })

            override fun parse(stream: InputStream): SaveProgressEntryRequest {
                var entry = ProgressEntryProto()
                CodedInputStream.newInstance(stream).fields { input, tag ->
                    if (tag == ((1 shl 3) or 2)) entry = entry(input.readByteArray()) else input.skipField(tag)
                }
                return SaveProgressEntryRequest(entry)
            }
        }

        private val saveResponseMarshaller = object : MethodDescriptor.Marshaller<Unit> {
            override fun stream(value: Unit): InputStream = ByteArrayInputStream(ByteArray(0))

            override fun parse(stream: InputStream) {
                CodedInputStream.newInstance(stream).fields { input, tag -> input.skipField(tag) }
            }
        }

        val listRequestMarshaller = object : MethodDescriptor.Marshaller<ListProgressRequest> {
            override fun stream(value: ListProgressRequest): InputStream = ByteArrayInputStream(
                bytes {
                    if (value.userId.isNotEmpty()) writeString(1, value.userId)
                    if (value.from.isNotEmpty()) writeString(2, value.from)
                    if (value.to.isNotEmpty()) writeString(3, value.to)
                },
            )

            override fun parse(stream: InputStream): ListProgressRequest {
                var request = ListProgressRequest()
                CodedInputStream.newInstance(stream).fields { input, tag ->
                    when (tag) {
                        (1 shl 3) or 2 -> request = request.copy(userId = input.readString())
                        (2 shl 3) or 2 -> request = request.copy(from = input.readString())
                        (3 shl 3) or 2 -> request = request.copy(to = input.readString())
                        else -> input.skipField(tag)
                    }
                }
                return request
            }
        }

        val listResponseMarshaller = object : MethodDescriptor.Marshaller<ListProgressResponse> {
            override fun stream(value: ListProgressResponse): InputStream = ByteArrayInputStream(
                bytes { value.entries.forEach { writeByteArray(1, entryBytes(it)) } },
            )

            override fun parse(stream: InputStream): ListProgressResponse {
                val entries = mutableListOf<ProgressEntryProto>()
                CodedInputStream.newInstance(stream).fields { input, tag ->
                    if (tag == ((1 shl 3) or 2)) entries.add(entry(input.readByteArray())) else input.skipField(tag)
                }
                return ListProgressResponse(entries.toList())
            }
        }

        private val saveMethod = method("SaveProgressEntry", saveRequestMarshaller, saveResponseMarshaller)
        private val listMethod = method("ListProgress", listRequestMarshaller, listResponseMarshaller)

        /** Числа в протоколе необязательные: отсутствие поля значит «не измеряли». */
        private fun entryBytes(entry: ProgressEntryProto): ByteArray = bytes {
            if (entry.day.isNotEmpty()) writeString(1, entry.day)
            entry.weightKg?.let { writeDouble(2, it) }
            entry.waistCm?.let { writeDouble(3, it) }
            entry.hipsCm?.let { writeDouble(4, it) }
            entry.chestCm?.let { writeDouble(5, it) }
            if (entry.comment.isNotEmpty()) writeString(6, entry.comment)
        }

        private fun entry(bytes: ByteArray): ProgressEntryProto {
            var entry = ProgressEntryProto()
            CodedInputStream.newInstance(bytes).fields { input, tag ->
                when (tag) {
                    (1 shl 3) or 2 -> entry = entry.copy(day = input.readString())
                    (2 shl 3) or 1 -> entry = entry.copy(weightKg = input.readDouble())
                    (3 shl 3) or 1 -> entry = entry.copy(waistCm = input.readDouble())
                    (4 shl 3) or 1 -> entry = entry.copy(hipsCm = input.readDouble())
                    (5 shl 3) or 1 -> entry = entry.copy(chestCm = input.readDouble())
                    (6 shl 3) or 2 -> entry = entry.copy(comment = input.readString())
                    else -> input.skipField(tag)
                }
            }
            return entry
        }

        private fun bytes(write: CodedOutputStream.() -> Unit): ByteArray {
            val bytes = ByteArrayOutputStream()
            val output = CodedOutputStream.newInstance(bytes)
            output.write()
            output.flush()
            return bytes.toByteArray()
        }

        private inline fun CodedInputStream.fields(read: (CodedInputStream, Int) -> Unit) {
            while (true) {
                val tag = readTag()
                if (tag == 0) break
                read(this, tag)
            }
        }

        private fun <Request, Response> method(
            name: String,
            request: MethodDescriptor.Marshaller<Request>,
            response: MethodDescriptor.Marshaller<Response>,
        ): MethodDescriptor<Request, Response> =
            MethodDescriptor.newBuilder<Request, Response>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName(SERVICE, name))
                .setRequestMarshaller(request)
                .setResponseMarshaller(response)
                .build()
    }
}
