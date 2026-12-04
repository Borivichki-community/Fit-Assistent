package dev.andre.nutritionist.domain.repository

/** Данные учётной записи на сервере входа. Имя пользователя и почту приложение не меняет. */
data class AccountInfo(
    val username: String,
    val email: String,
    val firstName: String,
    val lastName: String,
) {
    val fullName: String get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
}

interface AccountRepository {
    /** То, что известно по сохранённому входу, без обращения к серверу; null, если входа нет. */
    fun saved(): AccountInfo?

    suspend fun load(): Result<AccountInfo>

    suspend fun rename(firstName: String, lastName: String): Result<AccountInfo>
}
