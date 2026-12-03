package dev.andre.nutritionist.android.auth

import android.content.Intent
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.CodeVerifierUtil
import net.openid.appauth.ResponseTypeValues
import net.openid.appauth.connectivity.ConnectionBuilder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Интерфейс подготовки Intent для запуска системного браузера через Custom Tabs.
 */
interface AuthIntentProvider {
    suspend fun createAuthIntent(
        idpHint: String? = null,
        prompt: String? = null,
    ): Intent
}

/** Значение prompt, открывающее изменение профиля вместо входа. */
const val UPDATE_PROFILE_ACTION = "update_profile"

/**
 * Реализация на базе AppAuth с автоматической генерацией PKCE (Code Verifier + S256 Challenge).
 */
class AppAuthIntentProvider(
    private val authConfig: AuthConfig,
    private val authService: AuthorizationService,
    private val dispatchers: CoroutineDispatchers,
    private val connectionBuilder: ConnectionBuilder = AppAuthConnectionBuilder,
    private val pendingAuthorization: PendingAuthorization? = null,
) : AuthIntentProvider {

    override suspend fun createAuthIntent(
        idpHint: String?,
        prompt: String?,
    ): Intent {
        val request = createAuthRequest(idpHint, prompt)
        val callback = checkNotNull(pendingAuthorization)
        val uri = request.toUri()
        val browser = authService.createCustomTabsIntentBuilder(uri).build().intent.apply { data = uri }
        callback.save(request)
        return browser
    }

    internal suspend fun createAuthRequest(idpHint: String?, prompt: String?): AuthorizationRequest =
        withContext(dispatchers.io) {
            val serviceConfig = fetchConfiguration().forAuthFlow(prompt)
            val codeVerifier = CodeVerifierUtil.generateRandomCodeVerifier()

            val requestBuilder = AuthorizationRequest.Builder(
                serviceConfig,
                authConfig.clientId,
                ResponseTypeValues.CODE,
                authConfig.redirectUri,
            )
                .setScope(authConfig.scope)
                .setCodeVerifier(codeVerifier)

            val additionalParams = mutableMapOf<String, String>()
            if (!idpHint.isNullOrBlank()) {
                additionalParams["kc_idp_hint"] = idpHint
            }

            // Не вход, а изменение имени и фамилии на странице Keycloak (username там не меняется).
            if (prompt == UPDATE_PROFILE_ACTION) additionalParams["kc_action"] = "UPDATE_PROFILE"

            if (!prompt.isNullOrBlank() && prompt != "create" && prompt != UPDATE_PROFILE_ACTION) {
                requestBuilder.setPrompt(prompt)
            }

            if (additionalParams.isNotEmpty()) {
                requestBuilder.setAdditionalParameters(additionalParams)
            }

            requestBuilder.build()
        }

    private fun AuthorizationServiceConfiguration.forAuthFlow(prompt: String?): AuthorizationServiceConfiguration {
        if (prompt != "create") return this
        val registrationUri = authorizationEndpoint.buildUpon()
            .path(authorizationEndpoint.path.orEmpty().substringBeforeLast('/') + "/registrations")
            .build()
        return AuthorizationServiceConfiguration(registrationUri, tokenEndpoint)
    }

    private suspend fun fetchConfiguration(): AuthorizationServiceConfiguration =
        withContext(dispatchers.io) {
            val authEndpoint = authConfig.authEndpoint
            val tokenEndpoint = authConfig.tokenEndpoint
            if ((authEndpoint != null) && (tokenEndpoint != null)) {
                AuthorizationServiceConfiguration(authEndpoint, tokenEndpoint)
            } else {
                fetchFromDiscovery()
            }
        }

    private suspend fun fetchFromDiscovery(): AuthorizationServiceConfiguration =
        suspendCancellableCoroutine { continuation ->
            AuthorizationServiceConfiguration.fetchFromUrl(
                authConfig.discoveryUri,
                { config, exception ->
                    if (exception != null) {
                        continuation.resumeWithException(exception)
                    } else if (config != null) {
                        continuation.resume(config)
                    } else {
                        continuation.resumeWithException(
                            IllegalStateException("Failed to discover OpenID configuration"),
                        )
                    }
                },
                connectionBuilder,
            )
        }
}
