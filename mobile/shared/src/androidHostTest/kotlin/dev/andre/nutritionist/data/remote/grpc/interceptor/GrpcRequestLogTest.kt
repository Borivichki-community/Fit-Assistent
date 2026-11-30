package dev.andre.nutritionist.data.remote.grpc.interceptor

import dev.andre.nutritionist.data.remote.grpc.interceptors.UnifiedGrpcClientInterceptor
import io.grpc.CallOptions
import io.grpc.Channel
import io.grpc.ClientCall
import io.grpc.Metadata
import io.grpc.MethodDescriptor
import io.grpc.Status
import kotlin.test.Test
import kotlin.test.assertTrue

class GrpcRequestLogTest {

    private class FailingChannel : Channel() {
        override fun <RequestT, ResponseT> newCall(
            methodDescriptor: MethodDescriptor<RequestT, ResponseT>,
            callOptions: CallOptions,
        ): ClientCall<RequestT, ResponseT> = object : ClientCall<RequestT, ResponseT>() {
            override fun start(responseListener: Listener<ResponseT>, headers: Metadata) {
                responseListener.onClose(Status.UNAVAILABLE.withDescription("secret detail"), Metadata())
            }
            override fun request(numMessages: Int) {}
            override fun cancel(message: String?, cause: Throwable?) {}
            override fun halfClose() {}
            override fun sendMessage(message: RequestT) {}
        }

        override fun authority(): String = "localhost"
    }

    @Test
    fun `every finished request leaves one line without details`() {
        val marshaller = object : MethodDescriptor.Marshaller<String> {
            override fun stream(value: String) = value.byteInputStream()
            override fun parse(stream: java.io.InputStream) = stream.bufferedReader().readText()
        }
        val method = MethodDescriptor.newBuilder<String, String>()
            .setType(MethodDescriptor.MethodType.UNARY)
            .setFullMethodName("test/TestMethod")
            .setRequestMarshaller(marshaller)
            .setResponseMarshaller(marshaller)
            .build()
        val lines = mutableListOf<String>()
        val call = UnifiedGrpcClientInterceptor(requestLog = { lines.add(it) })
            .interceptCall(method, CallOptions.DEFAULT, FailingChannel())

        call.start(object : ClientCall.Listener<String>() {}, Metadata())

        val line = lines.single()
        assertTrue(Regex("test/TestMethod UNAVAILABLE \\d+ ms trace=[0-9a-f]{32}").matches(line), line)
    }
}
