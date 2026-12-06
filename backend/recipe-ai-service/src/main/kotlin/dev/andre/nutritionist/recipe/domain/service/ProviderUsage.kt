package dev.andre.nutritionist.recipe.domain.service

import java.time.Duration

/** Расход запросов к поставщикам моделей: у каждого и у всего сервиса есть дневной лимит. */
interface ProviderUsage {
    suspend fun isBlocked(provider: String): Boolean

    /** Занимает один запрос; false — дневной лимит поставщика или сервиса исчерпан. */
    suspend fun acquire(
        provider: String,
        dailyLimit: Int?,
    ): Boolean

    suspend fun block(
        provider: String,
        duration: Duration,
    )

    companion object {
        val UNLIMITED =
            object : ProviderUsage {
                override suspend fun isBlocked(provider: String) = false

                override suspend fun acquire(
                    provider: String,
                    dailyLimit: Int?,
                ) = true

                override suspend fun block(
                    provider: String,
                    duration: Duration,
                ) = Unit
            }
    }
}
