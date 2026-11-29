package dev.andre.nutritionist.android.fake

import dev.andre.nutritionist.android.auth.AuthStorage
import dev.andre.nutritionist.android.auth.TokenExchanger
import net.openid.appauth.TokenRequest
import net.openid.appauth.TokenResponse

/**
 * Ручной Fake для безопасного хранилища [AuthStorage].
 * Хранит сериализованный AuthState в памяти, исключая зависимости от Android Keystore.
 */
class FakeAuthStorage(
    initialJson: String? = null,
    initialRole: String? = null,
) : AuthStorage {

    var savedJson: String? = initialJson
    var savedRole: String? = initialRole
    var saveCallCount: Int = 0
    var clearCallCount: Int = 0
    private var pendingAuthorization: String? = null

    override fun getAuthStateJsonSync(): String? = savedJson

    override suspend fun getAuthStateJson(): String? = savedJson

    override suspend fun saveAuthStateJson(json: String) {
        savedJson = json
        saveCallCount++
    }

    override fun getUserRoleSync(): String? = savedRole

    override suspend fun saveUserRole(roleName: String) {
        savedRole = roleName
    }

    override suspend fun clear() {
        pendingAuthorization = null
        savedJson = null
        savedRole = null
        clearCallCount++
    }

    override suspend fun getPendingAuthorization(): String? = pendingAuthorization

    override suspend fun savePendingAuthorization(value: String?) {
        pendingAuthorization = value
    }
}

/**
 * Ручной Fake для [TokenExchanger].
 * Позволяет эмулировать успешный обмен authorization code на токены или сетевой сбой.
 */
class FakeTokenExchanger : TokenExchanger {

    var tokenResponseToReturn: TokenResponse? = null
    var exceptionToThrow: Exception? = null
    var exchangeCallCount: Int = 0

    override suspend fun exchange(request: TokenRequest): TokenResponse {
        exchangeCallCount++
        exceptionToThrow?.let { throw it }
        return requireNotNull(tokenResponseToReturn) {
            "FakeTokenExchanger: neither tokenResponseToReturn nor exceptionToThrow was set"
        }
    }
}
