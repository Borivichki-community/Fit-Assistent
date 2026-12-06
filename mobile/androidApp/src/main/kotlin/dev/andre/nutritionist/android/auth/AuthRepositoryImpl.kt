package dev.andre.nutritionist.android.auth

import android.content.Intent
import android.util.Log
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.AccessToken
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.UserRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.openid.appauth.AuthState
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.GrantTypeValues
import net.openid.appauth.TokenRequest

/**
 * Реализация [AuthRepository] с AppAuth и защищённым [AuthStorage].
 */
class AuthRepositoryImpl(
    private val authStorage: AuthStorage,
    private val tokenExchanger: TokenExchanger,
    private val dispatchers: CoroutineDispatchers,
    private val authConfig: AuthConfig? = null,
    private val pendingAuthorization: PendingAuthorization? = null,
    private val sessionTerminator: SessionTerminator? = null,
) : AuthRepository {

    private val sessionMutex = Mutex()
    @Volatile
    private var currentAuthState: AuthState = AuthState()
    @Volatile
    private var currentUserRole: UserRole? = null
    private val _authStateFlow = MutableStateFlow(false)

    init {
        // Восстановление сохранённого состояния сессии из безопасного хранилища
        val cachedJson = authStorage.getAuthStateJsonSync()
        if (!cachedJson.isNullOrBlank()) {
            runCatching {
                currentAuthState = AuthState.jsonDeserialize(cachedJson)
                _authStateFlow.value = currentAuthState.isAuthorized
            }
        }
        val cachedRole = authStorage.getUserRoleSync()
        if (!cachedRole.isNullOrBlank()) {
            currentUserRole = UserRole.entries.firstOrNull { it.name == cachedRole }
        }
    }

    override fun observeAuthState(): Flow<Boolean> = _authStateFlow.asStateFlow()

    override fun getAccessToken(): String? = currentAuthState.accessToken

    override fun getAccessTokenTyped(): AccessToken? =
        currentAuthState.accessToken?.let(::AccessToken)

    override fun getUserId(): UserId? {
        val parsedSub = currentAuthState.parsedIdToken?.subject
        if (!parsedSub.isNullOrBlank()) {
            return UserId(parsedSub)
        }
        val token = currentAuthState.idToken ?: currentAuthState.accessToken ?: return null
        return extractClaimFromJwt(token, "sub")?.let(::UserId)
    }

    override fun getUserDisplayName(): String? {
        val claims = currentAuthState.parsedIdToken?.additionalClaims
        val givenName = claims?.get("given_name") as? String
        if (!givenName.isNullOrBlank()) return givenName

        val name = claims?.get("name") as? String
        if (!name.isNullOrBlank()) return name

        val preferredUsername = claims?.get("preferred_username") as? String
        if (!preferredUsername.isNullOrBlank()) return preferredUsername

        val token = currentAuthState.idToken ?: currentAuthState.accessToken ?: return null
        return extractClaimFromJwt(token, "given_name")
            ?: extractClaimFromJwt(token, "name")
            ?: extractClaimFromJwt(token, "preferred_username")
    }

    override fun getUsername(): String? {
        val claim = currentAuthState.parsedIdToken?.additionalClaims?.get("preferred_username") as? String
        if (!claim.isNullOrBlank()) return claim
        val token = currentAuthState.idToken ?: currentAuthState.accessToken ?: return null
        return extractClaimFromJwt(token, "preferred_username")
    }

    override fun getUserEmail(): String? {
        val claims = currentAuthState.parsedIdToken?.additionalClaims
        val email = claims?.get("email") as? String
        if (!email.isNullOrBlank()) return email

        val token = currentAuthState.idToken ?: currentAuthState.accessToken ?: return null
        return extractClaimFromJwt(token, "email")
    }

    override fun getUserRole(): UserRole? {
        currentUserRole?.let { return it }
        if (!currentAuthState.isAuthorized) return null
        val roles = extractRealmRoles()
        return if (roles.contains(ROLE_COACH)) UserRole.COACH else null
    }

    override suspend fun setUserRole(role: UserRole): Unit = withContext(dispatchers.io) {
        sessionMutex.withLock {
            authStorage.saveUserRole(role.name)
            currentUserRole = role
        }
    }

    override fun isAuthenticated(): Boolean = currentAuthState.isAuthorized

    override suspend fun processAuthResponse(intent: Intent): Result<Unit> =
        withContext(dispatchers.io) {
            sessionMutex.withLock {
                runCatching {
                    AuthorizationException.fromIntent(intent)?.let { throw it }
                    val response = intent.data?.let { checkNotNull(pendingAuthorization).consume(it) }
                        ?: AuthorizationResponse.fromIntent(intent)
                        ?: throw IllegalArgumentException("Intent does not contain a valid AuthorizationResponse")
                    val tokenResponse = tokenExchanger.exchange(response.createTokenExchangeRequest())
                    val updated = AuthState().apply {
                        update(response, null)
                        update(tokenResponse, null)
                    }
                    if (currentAuthState.isAuthorized && currentAuthState.idToken != updated.idToken) {
                        currentUserRole = null
                        authStorage.clear()
                    }
                    saveSessionLocked(updated)
                }.onFailure { if (it is CancellationException) throw it }
                    // Запоздавший ответ прежней попытки не должен пугать ошибкой человека, который уже вошёл.
                    .recoverCatching { if (it is StaleAuthorizationResponse && currentAuthState.isAuthorized) Unit else throw it }
            }
        }

    override suspend fun logout(): Result<Unit> = withContext(dispatchers.io) {
        var refreshToken: String? = null // mutable by design: токен читается до очистки под тем же замком
        val cleared = sessionMutex.withLock {
            refreshToken = currentAuthState.refreshToken
            runCatching { clearSessionLocked() }.onFailure { if (it is CancellationException) throw it }
        }
        // Локальный выход уже выполнен. Серверный сеанс закрывается по возможности: без сети он истечёт сам.
        refreshToken?.let { token ->
            sessionTerminator?.end(token)?.onFailure { Log.w(LOG_TAG, "Server session was not closed", it) }
        }
        cleared
    }

    override suspend fun refreshIfNeeded(): Result<String> = refreshTokens(force = false, rejectedToken = null)

    override suspend fun forceRefresh(): Result<String> = forceRefresh(currentAuthState.accessToken)

    override suspend fun forceRefresh(rejectedToken: String?): Result<String> =
        refreshTokens(force = true, rejectedToken = rejectedToken)

    private suspend fun refreshTokens(force: Boolean, rejectedToken: String?): Result<String> =
        withContext(dispatchers.io) {
            sessionMutex.withLock {
                runCatching {
                    check(currentAuthState.isAuthorized) { "User is not authorized" }
                    val latestAccess = currentAuthState.accessToken
                    val alreadyRefreshed = force && latestAccess != rejectedToken
                    if (latestAccess != null && !currentAuthState.needsTokenRefresh && (!force || alreadyRefreshed)) {
                        return@runCatching latestAccess
                    }

                    val refreshToken = currentAuthState.refreshToken
                    if (refreshToken.isNullOrBlank()) {
                        clearSessionLocked()
                        error("Refresh token is missing for session refresh")
                    }
                    val response = tokenExchanger.exchange(buildRefreshTokenRequest(refreshToken))
                    val updated = AuthState.jsonDeserialize(currentAuthState.jsonSerializeString()).apply {
                        update(response, null)
                    }
                    val accessToken = checkNotNull(updated.accessToken) { "Refresh response has no access token" }
                    saveSessionLocked(updated)
                    accessToken
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    if (error is AuthorizationException &&
                        error.type == AuthorizationException.TYPE_OAUTH_TOKEN_ERROR &&
                        error.error == AuthorizationException.TokenRequestErrors.INVALID_GRANT.error
                    ) {
                        clearSessionLocked()
                    }
                }
            }
        }

    private suspend fun saveSessionLocked(updated: AuthState) {
        authStorage.saveAuthStateJson(updated.jsonSerializeString())
        currentAuthState = updated
        _authStateFlow.value = updated.isAuthorized
    }

    private fun buildRefreshTokenRequest(refreshToken: String): TokenRequest {
        val existingConfig = currentAuthState.authorizationServiceConfiguration
        if (existingConfig != null) {
            return currentAuthState.createTokenRefreshRequest()
        }
        val fallbackAuth = authConfig?.authEndpoint
        val fallbackToken = authConfig?.tokenEndpoint
        if (fallbackAuth != null && fallbackToken != null) {
            val config = AuthorizationServiceConfiguration(fallbackAuth, fallbackToken)
            val clientId = authConfig.clientId
            return TokenRequest.Builder(config, clientId)
                .setGrantType(GrantTypeValues.REFRESH_TOKEN)
                .setRefreshToken(refreshToken)
                .build()
        }
        throw IllegalStateException("No authorization configuration available for refresh request")
    }

    private suspend fun clearSessionLocked() {
        currentAuthState = AuthState()
        currentUserRole = null
        authStorage.clear()
        _authStateFlow.value = false
    }

    private fun extractRealmRoles(): Set<String> {
        val token = currentAuthState.accessToken ?: currentAuthState.idToken ?: return emptySet()
        return runCatching {
            val parts = token.split(".")
            if (parts.size < 2) return emptySet()
            val payloadBytes = android.util.Base64.decode(
                parts[1],
                android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP,
            )
            val json = org.json.JSONObject(String(payloadBytes, Charsets.UTF_8))
            val rolesArray = json.optJSONObject("realm_access")?.optJSONArray("roles") ?: return emptySet()
            buildSet {
                for (i in 0 until rolesArray.length()) {
                    val role = rolesArray.optString(i)
                    if (role.isNotBlank()) add(role)
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun extractClaimFromJwt(token: String, claimName: String): String? = runCatching {
        val parts = token.split(".")
        if (parts.size >= 2) {
            val payloadBytes = android.util.Base64.decode(
                parts[1],
                android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP,
            )
            val jsonString = String(payloadBytes, Charsets.UTF_8)
            val regex = """"$claimName"\s*:\s*"([^"]+)"""".toRegex()
            regex.find(jsonString)?.groupValues?.get(1)
        } else {
            null
        }
    }.getOrNull()

    private companion object {
        const val ROLE_COACH = "ROLE_COACH"
        const val LOG_TAG = "FitAppAuth"
    }
}
