package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.AuthorStatus

interface AuthorStatusRepository {
    suspend fun status(): Result<AuthorStatus>

    /** Просит администратора снять предел публикаций. */
    suspend fun requestTrusted(message: String): Result<AuthorStatus>
}
