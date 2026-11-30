package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.profile.v1.ClientErrorReportRequest
import com.budgetntr.proto.profile.v1.ClientErrorReportResponse
import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import io.grpc.ManagedChannel
import io.grpc.MethodDescriptor
import io.grpc.StatusException
import io.grpc.StatusRuntimeException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Отправка отчёта об ошибке с бинарным Protobuf-кодированием. */
class AndroidErrorReportGrpcServiceClient(
    private val channel: ManagedChannel,
) : ErrorReportGrpcServiceClient {

    override suspend fun reportClientError(request: ClientErrorReportRequest): ClientErrorReportResponse = try {
        channel.unaryCall(reportMethod, request)
    } catch (e: StatusException) {
        throw GrpcErrorMapper.map(e)
    } catch (e: StatusRuntimeException) {
        throw GrpcErrorMapper.map(e)
    }

    private companion object {
        val reportMethod: MethodDescriptor<ClientErrorReportRequest, ClientErrorReportResponse> =
            MethodDescriptor.newBuilder<ClientErrorReportRequest, ClientErrorReportResponse>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(
                    MethodDescriptor.generateFullMethodName(
                        "com.budgetntr.profile.v1.ProfileService",
                        "ReportClientError",
                    ),
                )
                .setRequestMarshaller(ClientErrorReportMarshaller)
                .setResponseMarshaller(ClientErrorReportResponseMarshaller)
                .build()
    }
}

/** Тем же представлением отчёт хранится в файле до отправки. */
object ClientErrorReportMarshaller : MethodDescriptor.Marshaller<ClientErrorReportRequest> {
    override fun stream(value: ClientErrorReportRequest): InputStream {
        val bytes = ByteArrayOutputStream()
        val output = CodedOutputStream.newInstance(bytes)
        val texts = listOf(
            value.reportId, value.kind, value.message, value.stackTrace, value.comment,
            value.subject, value.appVersion, value.androidVersion, value.deviceModel,
        )
        texts.forEachIndexed { index, text -> if (text.isNotEmpty()) output.writeString(index + 1, text) }
        if (value.occurredAtEpochMs != 0L) output.writeInt64(10, value.occurredAtEpochMs)
        output.flush()
        return ByteArrayInputStream(bytes.toByteArray())
    }

    override fun parse(stream: InputStream): ClientErrorReportRequest {
        val input = CodedInputStream.newInstance(stream)
        val texts = Array(9) { "" }
        var occurredAt = 0L
        while (true) {
            val tag = input.readTag()
            if (tag == 0) break
            val field = tag ushr 3
            when {
                field in 1..9 && tag and 7 == 2 -> texts[field - 1] = input.readString()
                tag == (10 shl 3 or 0) -> occurredAt = input.readInt64()
                else -> input.skipField(tag)
            }
        }
        return ClientErrorReportRequest(
            reportId = texts[0], kind = texts[1], message = texts[2], stackTrace = texts[3], comment = texts[4],
            subject = texts[5], appVersion = texts[6], androidVersion = texts[7], deviceModel = texts[8],
            occurredAtEpochMs = occurredAt,
        )
    }
}

private object ClientErrorReportResponseMarshaller : MethodDescriptor.Marshaller<ClientErrorReportResponse> {
    override fun stream(value: ClientErrorReportResponse): InputStream {
        val bytes = ByteArrayOutputStream()
        val output = CodedOutputStream.newInstance(bytes)
        if (value.accepted) output.writeBool(1, true)
        output.flush()
        return ByteArrayInputStream(bytes.toByteArray())
    }

    override fun parse(stream: InputStream): ClientErrorReportResponse {
        val input = CodedInputStream.newInstance(stream)
        var accepted = false
        while (true) {
            val tag = input.readTag()
            if (tag == 0) break
            if (tag == (1 shl 3 or 0)) accepted = input.readBool() else input.skipField(tag)
        }
        return ClientErrorReportResponse(accepted)
    }
}
