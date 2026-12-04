package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.profile.v1.LegalRequest
import com.budgetntr.proto.profile.v1.LegalStatusResponse
import com.budgetntr.proto.recipe.v1.BlockedUsersResponse
import com.budgetntr.proto.recipe.v1.SetUserBlockedRequest
import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import io.grpc.ManagedChannel
import io.grpc.MethodDescriptor
import io.grpc.StatusException
import io.grpc.StatusRuntimeException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Android-реализация согласий и чёрного списка с бинарным Protobuf-кодированием. */
class AndroidSafetyGrpcServiceClient(
    private val channel: ManagedChannel,
) : SafetyGrpcServiceClient {

    override suspend fun acceptLegal(request: LegalRequest): LegalStatusResponse = call(acceptLegalMethod, request)

    override suspend fun getLegalStatus(request: LegalRequest): LegalStatusResponse = call(legalStatusMethod, request)

    override suspend fun setUserBlocked(request: SetUserBlockedRequest): BlockedUsersResponse =
        call(setBlockedMethod, request)

    override suspend fun listBlockedUsers(): BlockedUsersResponse = call(listBlockedMethod, Unit)

    /** Ошибка приходит доменной, чтобы отсутствие связи отличалось от отказа сервера. */
    private suspend fun <Req, Resp> call(method: MethodDescriptor<Req, Resp>, request: Req): Resp = try {
        channel.unaryCall(method, request)
    } catch (e: StatusException) {
        throw GrpcErrorMapper.map(e)
    } catch (e: StatusRuntimeException) {
        throw GrpcErrorMapper.map(e)
    }

    internal companion object {
        private const val PROFILE = "com.budgetntr.profile.v1.ProfileService"
        private const val RECIPE = "com.budgetntr.recipe.v1.RecipeAiService"

        val legalRequestMarshaller = marshaller<LegalRequest>(
            write = { value -> if (value.version.isNotEmpty()) writeString(1, value.version) },
            read = { input ->
                var version = ""
                input.eachField { tag -> if (tag == (1 shl 3 or 2)) version = input.readString() else input.skipField(tag) }
                LegalRequest(version)
            },
        )

        val legalStatusMarshaller = marshaller<LegalStatusResponse>(
            write = { value -> if (value.accepted) writeBool(1, true) },
            read = { input ->
                var accepted = false
                input.eachField { tag -> if (tag == (1 shl 3 or 0)) accepted = input.readBool() else input.skipField(tag) }
                LegalStatusResponse(accepted)
            },
        )

        val setBlockedMarshaller = marshaller<SetUserBlockedRequest>(
            write = { value ->
                if (value.userId.isNotEmpty()) writeString(1, value.userId)
                if (value.blocked) writeBool(2, true)
            },
            read = { input ->
                var userId = ""
                var blocked = false
                input.eachField { tag ->
                    when (tag) {
                        (1 shl 3 or 2) -> userId = input.readString()
                        (2 shl 3 or 0) -> blocked = input.readBool()
                        else -> input.skipField(tag)
                    }
                }
                SetUserBlockedRequest(userId, blocked)
            },
        )

        val blockedUsersMarshaller = marshaller<BlockedUsersResponse>(
            write = { value -> value.userIds.forEach { writeString(1, it) } },
            read = { input ->
                val ids = mutableListOf<String>()
                input.eachField { tag -> if (tag == (1 shl 3 or 2)) ids.add(input.readString()) else input.skipField(tag) }
                BlockedUsersResponse(ids)
            },
        )

        private val emptyMarshaller = marshaller<Unit>(write = {}, read = {})

        private val acceptLegalMethod = unary(PROFILE, "AcceptLegal", legalRequestMarshaller, legalStatusMarshaller)
        private val legalStatusMethod = unary(PROFILE, "GetLegalStatus", legalRequestMarshaller, legalStatusMarshaller)
        private val setBlockedMethod = unary(RECIPE, "SetUserBlocked", setBlockedMarshaller, blockedUsersMarshaller)
        private val listBlockedMethod = unary(RECIPE, "ListBlockedUsers", emptyMarshaller, blockedUsersMarshaller)

        private fun <Req, Resp> unary(
            service: String,
            name: String,
            request: MethodDescriptor.Marshaller<Req>,
            response: MethodDescriptor.Marshaller<Resp>,
        ): MethodDescriptor<Req, Resp> = MethodDescriptor.newBuilder<Req, Resp>()
            .setType(MethodDescriptor.MethodType.UNARY)
            .setFullMethodName(MethodDescriptor.generateFullMethodName(service, name))
            .setRequestMarshaller(request)
            .setResponseMarshaller(response)
            .build()

        private fun <T> marshaller(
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

        private inline fun CodedInputStream.eachField(block: (Int) -> Unit) {
            while (true) {
                val tag = readTag()
                if (tag == 0) break
                block(tag)
            }
        }
    }
}
