package dev.andre.nutritionist.android.auth

import android.net.Uri
import android.util.Base64
import dev.andre.nutritionist.domain.auth.AuthTokenProvider
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.repository.AccountInfo
import dev.andre.nutritionist.domain.repository.AccountRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import net.openid.appauth.connectivity.ConnectionBuilder
import org.json.JSONObject
import java.io.IOException

/**
 * Имя и фамилия через Account REST API Keycloak: пользователь меняет их своим токеном. Имя пользователя
 * realm менять не даёт, почту приложение отправляет прежней.
 */
class KeycloakAccountRepository(
    private val authConfig: AuthConfig,
    private val tokens: AuthTokenProvider,
    private val connectionBuilder: ConnectionBuilder,
    private val dispatchers: CoroutineDispatchers,
) : AccountRepository {

    override fun saved(): AccountInfo? {
        val payload = tokens.getAccessToken()?.split('.')?.getOrNull(1) ?: return null
        return runCatching {
            val claims = JSONObject(String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8))
            AccountInfo(
                username = claims.optString("preferred_username"),
                email = claims.optString("email"),
                firstName = claims.optString("given_name"),
                lastName = claims.optString("family_name"),
            )
        }.getOrNull()
    }

    override suspend fun load(): Result<AccountInfo> = call { token -> read(token).toInfo() }

    override suspend fun rename(firstName: String, lastName: String): Result<AccountInfo> = call { token ->
        // Сервер ждёт запись целиком: то, что приложение не меняет, возвращается как было.
        val account = read(token).put("firstName", firstName).put("lastName", lastName)
        request(token, "POST", account.toString())
        // Имя в приложении берётся из токена, поэтому он обновляется сразу.
        tokens.forceRefresh(token).onFailure { if (it is CancellationException) throw it }
        account.toInfo()
    }

    private suspend fun call(action: suspend (token: String) -> AccountInfo): Result<AccountInfo> =
        withContext(dispatchers.io) {
            try {
                Result.success(action(tokens.refreshIfNeeded().getOrThrow()))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (unreachable: IOException) {
                Result.failure(DomainError.NetworkUnavailable("Нет связи с сервером входа"))
            } catch (failure: Exception) {
                Result.failure(failure)
            }
        }

    private fun read(token: String): JSONObject = JSONObject(request(token, "GET", body = null))

    private fun request(token: String, method: String, body: String?): String {
        val address = Uri.parse(authConfig.accountConsoleUri().toString() + "/")
            .buildUpon()
            .appendQueryParameter("userProfileMetadata", "false")
            .build()
        val connection = connectionBuilder.openConnection(address)
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.requestMethod = method
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Accept", "application/json")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            return when (val status = connection.responseCode) {
                in SUCCESS -> connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                BAD_REQUEST, CONFLICT -> throw DomainError.ValidationError("name", "Сервер не принял такое имя")
                UNAUTHORIZED, FORBIDDEN -> throw DomainError.Forbidden("Сервер входа не разрешил изменить данные")
                else -> throw IOException("Account request failed with HTTP $status")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun JSONObject.toInfo() = AccountInfo(
        username = optString("username"),
        email = optString("email"),
        firstName = optString("firstName"),
        lastName = optString("lastName"),
    )

    private companion object {
        const val TIMEOUT_MS = 8_000
        const val BAD_REQUEST = 400
        const val UNAUTHORIZED = 401
        const val FORBIDDEN = 403
        const val CONFLICT = 409
        val SUCCESS = 200..299
    }
}
