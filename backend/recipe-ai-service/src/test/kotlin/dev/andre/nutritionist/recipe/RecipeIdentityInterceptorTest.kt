package dev.andre.nutritionist.recipe

import com.budgetntr.proto.recipe.v1.RecipeAiServiceGrpc
import dev.andre.nutritionist.recipe.infrastructure.grpc.RecipeIdentityInterceptor
import dev.andre.nutritionist.recipe.infrastructure.grpc.client.CatalogClient
import io.grpc.Attributes
import io.grpc.Grpc
import io.grpc.Metadata
import io.grpc.MethodDescriptor
import io.grpc.ServerCall
import io.grpc.ServerCallHandler
import io.grpc.Status
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.lang.reflect.Proxy
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSession
import javax.security.auth.x500.X500Principal

/** Правила доверия к вызывающему по клиентскому сертификату: так сервис работает в режиме gateway. */
class RecipeIdentityInterceptorTest {
    private val interceptor = RecipeIdentityInterceptor()
    private val checkAccess = RecipeAiServiceGrpc.getCheckCoachAccessMethod()
    private val listLinks = RecipeAiServiceGrpc.getListCoachLinksMethod()

    @Test
    fun `gateway certificate may call any method`() {
        assertNull(rejection(checkAccess, certificate("fitassistant-envoy")))
        assertNull(rejection(listLinks, certificate("fitassistant-envoy")))
    }

    @Test
    fun `neighbour service certificate may check coach access`() {
        assertNull(rejection(checkAccess, certificate("fitassistant-diary")))
    }

    @Test
    fun `neighbour service certificate may not call other methods`() {
        assertEquals(Status.Code.UNAUTHENTICATED, rejection(listLinks, certificate("fitassistant-diary")))
    }

    @Test
    fun `dev bypass header is ignored over TLS`() {
        assertEquals(
            Status.Code.UNAUTHENTICATED,
            rejection(listLinks, certificate("fitassistant-diary"), headers(devBypass = true)),
        )
        assertEquals(Status.Code.UNAUTHENTICATED, rejection(listLinks, certificate(null), headers(devBypass = true)))
    }

    @Test
    fun `unknown certificate is rejected`() {
        assertEquals(Status.Code.UNAUTHENTICATED, rejection(checkAccess, certificate("someone-else")))
    }

    @Test
    fun `dev bypass header works on a plaintext local connection`() {
        assertNull(rejection(listLinks, session = null, headers = headers(devBypass = true)))
        assertEquals(Status.Code.UNAUTHENTICATED, rejection(listLinks, session = null))
    }

    @Test
    fun `trusted certificate still needs a user id`() {
        assertEquals(
            Status.Code.UNAUTHENTICATED,
            rejection(checkAccess, certificate("fitassistant-diary"), Metadata()),
        )
    }

    /** Возвращает код отказа или null, если вызов дошёл до обработчика. */
    private fun <ReqT, RespT> rejection(
        method: MethodDescriptor<ReqT, RespT>,
        session: SSLSession?,
        headers: Metadata = headers(devBypass = false),
    ): Status.Code? {
        val call = RecordingCall(method, session)
        val handler = ServerCallHandler<ReqT, RespT> { _, _ -> object : ServerCall.Listener<ReqT>() {} }
        interceptor.interceptCall(call, headers, handler)
        return call.closedWith?.code
    }

    private fun headers(devBypass: Boolean): Metadata =
        Metadata().apply {
            put(CatalogClient.userHeader, "coach-1")
            if (devBypass) put(CatalogClient.devBypassHeader, "true")
        }

    /** Сессия TLS, в которой известен только сертификат клиента; null означает, что он не предъявлен. */
    private fun certificate(commonName: String?): SSLSession =
        Proxy.newProxyInstance(SSLSession::class.java.classLoader, arrayOf(SSLSession::class.java)) { _, method, _ ->
            check(method.name == "getPeerPrincipal") { "Unexpected SSLSession call: ${method.name}" }
            commonName?.let { X500Principal("CN=$it") } ?: throw SSLPeerUnverifiedException("No client certificate")
        } as SSLSession

    private class RecordingCall<ReqT, RespT>(
        private val method: MethodDescriptor<ReqT, RespT>,
        private val session: SSLSession?,
    ) : ServerCall<ReqT, RespT>() {
        var closedWith: Status? = null

        override fun request(numMessages: Int) = Unit

        override fun sendHeaders(headers: Metadata) = Unit

        override fun sendMessage(message: RespT) = Unit

        override fun close(
            status: Status,
            trailers: Metadata,
        ) {
            closedWith = status
        }

        override fun isCancelled(): Boolean = false

        override fun getMethodDescriptor(): MethodDescriptor<ReqT, RespT> = method

        override fun getAttributes(): Attributes {
            val builder = Attributes.newBuilder()
            session?.let { builder.set(Grpc.TRANSPORT_ATTR_SSL_SESSION, it) }
            return builder.build()
        }
    }
}
