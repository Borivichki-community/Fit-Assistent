package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.recipe.v1.AuthorStatusResponse
import com.budgetntr.proto.recipe.v1.GetAuthorStatusRequest
import com.budgetntr.proto.recipe.v1.RequestTrustedAuthorRequest
import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import io.grpc.ManagedChannel
import io.grpc.MethodDescriptor
import io.grpc.StatusException
import io.grpc.StatusRuntimeException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Android-реализация методов статуса автора с бинарным Protobuf-кодированием. */
class AndroidAuthorStatusGrpcServiceClient(
    private val channel: ManagedChannel,
) : AuthorStatusGrpcServiceClient {

    override suspend fun getAuthorStatus(request: GetAuthorStatusRequest): AuthorStatusResponse =
        call(getStatusMethod, request)

    override suspend fun requestTrustedAuthor(request: RequestTrustedAuthorRequest): AuthorStatusResponse =
        call(requestTrustedMethod, request)

    private suspend fun <Req, Resp> call(method: MethodDescriptor<Req, Resp>, request: Req): Resp = try {
        channel.unaryCall(method, request)
    } catch (e: StatusException) {
        throw GrpcErrorMapper.map(e)
    } catch (e: StatusRuntimeException) {
        throw GrpcErrorMapper.map(e)
    }

    internal companion object {
        private const val SERVICE = "com.budgetntr.recipe.v1.RecipeAiService"

        val statusMarshaller = codec<AuthorStatusResponse>(
            write = { value ->
                if (value.publishedRecipes != 0) writeInt32(1, value.publishedRecipes)
                if (value.publishedLimit != 0) writeInt32(2, value.publishedLimit)
                if (value.requestState.isNotEmpty()) writeString(3, value.requestState)
            },
            read = { input ->
                var published = 0
                var limit = 0
                var state = ""
                while (true) {
                    val tag = input.readTag()
                    if (tag == 0) break
                    when (tag) {
                        (1 shl 3 or 0) -> published = input.readInt32()
                        (2 shl 3 or 0) -> limit = input.readInt32()
                        (3 shl 3 or 2) -> state = input.readString()
                        else -> input.skipField(tag)
                    }
                }
                AuthorStatusResponse(published, limit, state)
            },
        )

        val requestMarshaller = codec<RequestTrustedAuthorRequest>(
            write = { value -> if (value.message.isNotEmpty()) writeString(1, value.message) },
            read = { input ->
                var message = ""
                while (true) {
                    val tag = input.readTag()
                    if (tag == 0) break
                    if (tag == (1 shl 3 or 2)) message = input.readString() else input.skipField(tag)
                }
                RequestTrustedAuthorRequest(message)
            },
        )

        private val getStatusMethod = method(
            "GetAuthorStatus",
            codec<GetAuthorStatusRequest>(write = {}, read = { GetAuthorStatusRequest() }),
        )

        private val requestTrustedMethod = method("RequestTrustedAuthor", requestMarshaller)

        private fun <Req> method(
            name: String,
            request: MethodDescriptor.Marshaller<Req>,
        ): MethodDescriptor<Req, AuthorStatusResponse> =
            MethodDescriptor.newBuilder<Req, AuthorStatusResponse>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName(SERVICE, name))
                .setRequestMarshaller(request)
                .setResponseMarshaller(statusMarshaller)
                .build()

        private fun <T> codec(
            write: CodedOutputStream.(T) -> Unit,
            read: (CodedInputStream) -> T,
        ): MethodDescriptor.Marshaller<T> = object : MethodDescriptor.Marshaller<T> {
            override fun stream(value: T): InputStream {
                val bytes = ByteArrayOutputStream()
                val output = CodedOutputStream.newInstance(bytes)
                output.write(value)
                output.flush()
                return ByteArrayInputStream(bytes.toByteArray())
            }

            override fun parse(stream: InputStream): T = read(CodedInputStream.newInstance(stream))
        }
    }
}
