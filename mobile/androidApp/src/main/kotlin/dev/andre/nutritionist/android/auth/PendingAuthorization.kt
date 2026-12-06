package dev.andre.nutritionist.android.auth

import android.net.Uri
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import org.json.JSONObject

class PendingAuthorization(
    private val storage: AuthStorage,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()

    suspend fun save(request: AuthorizationRequest) = mutex.withLock {
        storage.savePendingAuthorization(
            JSONObject()
                .put("request", request.jsonSerializeString())
                .put("expiresAt", nowMillis() + REQUEST_LIFETIME_MS)
                .toString(),
        )
    }

    suspend fun consume(uri: Uri): AuthorizationResponse = mutex.withLock {
        val saved = checkNotNull(storage.getPendingAuthorization()) { "Войдите заново" }
        val data = JSONObject(saved)
        if (data.getLong("expiresAt") <= nowMillis()) {
            storage.savePendingAuthorization(null)
            error("Время входа истекло. Войдите заново.")
        }
        val request = AuthorizationRequest.jsonDeserialize(data.getString("request"))
        val state = uri.getQueryParameters("state").singleOrNull()
        if (!(
                uri.scheme == request.redirectUri.scheme &&
                    uri.encodedAuthority == request.redirectUri.encodedAuthority &&
                    uri.encodedPath.orEmpty() == request.redirectUri.encodedPath.orEmpty() &&
                    !state.isNullOrBlank() && state == request.state
                )
        ) {
            throw StaleAuthorizationResponse()
        }
        storage.savePendingAuthorization(null)
        if (uri.getQueryParameter("error") != null) throw AuthorizationException.fromOAuthRedirect(uri)
        require(!uri.getQueryParameters("code").singleOrNull().isNullOrBlank()) { "Сервер не вернул код входа." }
        AuthorizationResponse.Builder(request).fromUri(uri).build()
    }

    private companion object {
        const val REQUEST_LIFETIME_MS = 10 * 60 * 1000L
    }
}

/** Ответ от более ранней попытки входа (вторая попытка заменила первую или вход уже выполнен). */
class StaleAuthorizationResponse : IllegalArgumentException("Ответ не соответствует попытке входа.")
