package dev.andre.nutritionist.domain.auth

interface AuthTokenProvider {
    fun getAccessToken(): String?
    fun isAuthenticated(): Boolean
    suspend fun refreshIfNeeded(): Result<String>
    suspend fun forceRefresh(): Result<String> = refreshIfNeeded()
    suspend fun forceRefresh(rejectedToken: String?): Result<String> = forceRefresh()
}
