package dev.andre.nutritionist.android.auth

import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import net.openid.appauth.connectivity.ConnectionBuilder
import java.net.URLEncoder

/**
 * Завершает сеанс на сервере входа. Без этого браузер остаётся авторизованным под прежним пользователем,
 * и вход под другим аккаунтом заканчивается ошибкой.
 */
fun interface SessionTerminator {
    suspend fun end(refreshToken: String): Result<Unit>
}

/** Выход клиента с PKCE из Keycloak: сеанс закрывается по refresh-токену, браузер не открывается. */
class KeycloakSessionTerminator(
    private val authConfig: AuthConfig,
    private val connectionBuilder: ConnectionBuilder,
    private val dispatchers: CoroutineDispatchers,
) : SessionTerminator {

    override suspend fun end(refreshToken: String): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            val connection = connectionBuilder.openConnection(authConfig.logoutUri())
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                val form = "client_id=${encode(authConfig.clientId)}&refresh_token=${encode(refreshToken)}"
                connection.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                check(status in SUCCESS) { "Logout request failed with HTTP $status" }
            } finally {
                connection.disconnect()
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    private companion object {
        /** Выход не должен надолго задерживать пользователя, когда сервер недоступен. */
        const val TIMEOUT_MS = 4_000
        val SUCCESS = 200..299
    }
}
