package dev.andre.nutritionist.android.auth

import android.net.Uri

/**
 * Конфигурация клиента OAuth 2.0 / OpenID Connect для взаимодействия с Keycloak.
 *
 * Все параметры имеют безопасные значения по умолчанию для локального окружения,
 * но могут переопределяться через Koin DI или BuildConfig без хардкода секретов.
 * Для публичного клиента (public client) с PKCE client_secret не используется.
 */
data class AuthConfig(
    val clientId: String = DEFAULT_CLIENT_ID,
    val redirectUri: Uri = Uri.parse(DEFAULT_REDIRECT_URI),
    val discoveryUri: Uri = Uri.parse(DEFAULT_DISCOVERY_URI),
    val authEndpoint: Uri? = Uri.parse(DEFAULT_AUTH_ENDPOINT),
    val tokenEndpoint: Uri? = Uri.parse(DEFAULT_TOKEN_ENDPOINT),
    val scope: String = DEFAULT_SCOPE,
) {
    /** Страница аккаунта Keycloak того же realm: пароль и активные сеансы. */
    fun accountConsoleUri(): Uri = Uri.parse(realmUrl() + "/account")

    /** Страница входа и сеансов кабинета: смена пароля и список устройств, без личных данных. */
    fun securityConsoleUri(): Uri = Uri.parse(realmUrl() + "/account/#/security/signingin")

    /** Адрес завершения сеанса того же realm. */
    fun logoutUri(): Uri = Uri.parse(realmUrl() + "/protocol/openid-connect/logout")

    private fun realmUrl(): String = discoveryUri.toString().removeSuffix("/.well-known/openid-configuration")

    companion object {
        fun forHost(host: String): AuthConfig = forRealm("http://$host:8080/realms/FitAssistant")

        fun forRealm(realm: String, redirect: String = DEFAULT_REDIRECT_URI): AuthConfig {
            return AuthConfig(
                redirectUri = Uri.parse(redirect),
                discoveryUri = Uri.parse("$realm/.well-known/openid-configuration"),
                authEndpoint = Uri.parse("$realm/protocol/openid-connect/auth"),
                tokenEndpoint = Uri.parse("$realm/protocol/openid-connect/token"),
            )
        }

        const val DEFAULT_CLIENT_ID: String = "fitassistant-mobile"
        const val DEFAULT_REDIRECT_URI: String = "com.budgetntr.fitassistant://oauth2redirect"
        const val DEFAULT_DISCOVERY_URI: String =
            "http://10.0.2.2:8080/realms/FitAssistant/.well-known/openid-configuration"
        const val DEFAULT_AUTH_ENDPOINT: String =
            "http://10.0.2.2:8080/realms/FitAssistant/protocol/openid-connect/auth"
        const val DEFAULT_TOKEN_ENDPOINT: String =
            "http://10.0.2.2:8080/realms/FitAssistant/protocol/openid-connect/token"
        const val DEFAULT_SCOPE: String = "openid profile email"
    }
}
