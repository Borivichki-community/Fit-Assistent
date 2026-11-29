package dev.andre.nutritionist.android.auth

/**
 * Интерфейс абстрактного безопасного хранилища состояния авторизации (JSON-строка AuthState).
 * Позволяет изолировать доменную логику и тесты от системного Android Keystore с помощью Fakes.
 */
interface AuthStorage {
    fun getAuthStateJsonSync(): String?
    suspend fun getAuthStateJson(): String?
    suspend fun saveAuthStateJson(json: String)
    fun getUserRoleSync(): String?
    suspend fun saveUserRole(roleName: String)
    suspend fun getPendingAuthorization(): String?
    suspend fun savePendingAuthorization(value: String?)
    suspend fun clear()
}
