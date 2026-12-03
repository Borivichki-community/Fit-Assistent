package dev.andre.nutritionist.catalog.grpc.security

import com.fasterxml.jackson.databind.ObjectMapper
import io.grpc.Context
import io.grpc.Contexts
import io.grpc.Metadata
import io.grpc.ServerCall
import io.grpc.ServerCallHandler
import io.grpc.ServerInterceptor
import org.slf4j.MDC
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.grpc.server.GlobalServerInterceptor
import org.springframework.stereotype.Component
import java.util.Base64

/**
 * Серверный интерцептор безопасности gRPC для catalog-price-service.
 *
 * 1. Считывает заголовок `x-user-id` и `x-user-roles`, прокинутые Envoy Gateway после валидации JWT.
 *    Токен из `authorization` сервис не разбирает: подпись проверяет только шлюз.
 * 2. Формирует [AuthContext] и помещает его в gRPC [Context], делая доступным в Kotlin Coroutines.
 * 3. Записывает `userId` в [MDC] для структурированного JSON-логирования.
 */
@Component
@GlobalServerInterceptor
@Order(SecurityGrpcInterceptor.ORDER_PRIORITY)
class SecurityGrpcInterceptor(
    private val objectMapper: ObjectMapper = ObjectMapper(),
) : ServerInterceptor {
    override fun <ReqT, RespT> interceptCall(
        call: ServerCall<ReqT, RespT>,
        headers: Metadata,
        next: ServerCallHandler<ReqT, RespT>,
    ): ServerCall.Listener<ReqT> {
        val authContext = extractAuthContext(headers)

        val previousMdcUserId = MDC.get(MDC_USER_ID_KEY)
        if (authContext.isAuthenticated && !authContext.userId.isNullOrBlank()) {
            MDC.put(MDC_USER_ID_KEY, authContext.userId)
        }

        val grpcContext = Context.current().withValue(AuthContext.AUTH_CONTEXT_KEY, authContext)
        val listener = Contexts.interceptCall(grpcContext, call, headers, next)

        return object : io.grpc.ForwardingServerCallListener.SimpleForwardingServerCallListener<ReqT>(listener) {
            override fun onComplete() {
                try {
                    super.onComplete()
                } finally {
                    cleanMdc(previousMdcUserId)
                }
            }

            override fun onCancel() {
                try {
                    super.onCancel()
                } finally {
                    cleanMdc(previousMdcUserId)
                }
            }
        }
    }

    private fun cleanMdc(previousMdcUserId: String?) {
        if (previousMdcUserId != null) {
            MDC.put(MDC_USER_ID_KEY, previousMdcUserId)
        } else {
            MDC.remove(MDC_USER_ID_KEY)
        }
    }

    private fun extractAuthContext(headers: Metadata): AuthContext {
        val gatewayUserId = headers.get(X_USER_ID_HEADER)?.trim()
        if (gatewayUserId.isNullOrBlank()) {
            return AuthContext.UNAUTHENTICATED
        }
        return AuthContext(
            userId = gatewayUserId,
            roles = parseRolesFromHeader(headers.get(X_USER_ROLES_HEADER)),
            isAuthenticated = true,
        )
    }

    private fun parseRolesFromHeader(rolesHeader: String?): Set<String> {
        val trimmed = decodeRolesHeader(rolesHeader?.trim().orEmpty())
        if (trimmed.isEmpty()) {
            return setOf(AuthContext.ROLE_USER)
        }
        val roles =
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                parseJsonRoles(trimmed)
            } else {
                trimmed
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toSet()
            }
        return roles.ifEmpty { setOf(AuthContext.ROLE_USER) }
    }

    /**
     * Envoy Gateway передаёт массив ролей из `claimToHeaders` как base64 от JSON.
     * Внутренние вызовы присылают список через запятую, и он остаётся без изменений.
     */
    private fun decodeRolesHeader(header: String): String =
        runCatching { String(Base64.getDecoder().decode(header), Charsets.UTF_8) }
            .getOrNull()
            ?.takeIf { it.startsWith("[") && it.endsWith("]") }
            ?: header

    private fun parseJsonRoles(json: String): Set<String> =
        runCatching {
            val node = objectMapper.readTree(json)
            if (node.isArray) {
                node
                    .mapNotNull { it.asText() }
                    .filter { it.isNotBlank() }
                    .toSet()
            } else {
                setOf(AuthContext.ROLE_USER)
            }
        }.getOrDefault(setOf(AuthContext.ROLE_USER))

    companion object {
        const val ORDER_PRIORITY: Int = Ordered.HIGHEST_PRECEDENCE + 20
        const val MDC_USER_ID_KEY = "userId"

        val X_USER_ID_HEADER: Metadata.Key<String> =
            Metadata.Key.of("x-user-id", Metadata.ASCII_STRING_MARSHALLER)

        val X_USER_ROLES_HEADER: Metadata.Key<String> =
            Metadata.Key.of("x-user-roles", Metadata.ASCII_STRING_MARSHALLER)
    }
}
