package dev.andre.nutritionist.recipe.infrastructure.llm

import java.time.Duration

fun interface LlmClient {
    suspend fun generate(
        prompt: String,
        traceparent: String?,
    ): String

    /** Поставщики в порядке обращения. Клиент одного поставщика отвечает за себя сам. */
    fun routes(): List<LlmRoute> = listOf(LlmRoute(LlmRoute.PRIMARY, this))
}

/** Один поставщик модели: у каждого свой дневной лимит запросов и своё время ожидания. */
class LlmRoute(
    val name: String,
    val client: LlmClient,
    val dailyLimit: Int? = null,
    val timeout: Duration? = null,
) {
    companion object {
        const val PRIMARY = "gemini"
    }
}

/** Несколько поставщиков за одним интерфейсом: переключает их генератор меню. */
class RoutedLlmClient(
    private val providers: List<LlmRoute>,
) : LlmClient {
    override suspend fun generate(
        prompt: String,
        traceparent: String?,
    ): String {
        val first = providers.firstOrNull() ?: throw MenuUnavailable("No LLM provider is configured")
        return first.client.generate(prompt, traceparent)
    }

    override fun routes(): List<LlmRoute> = providers
}

class ProviderFailure(
    val retryable: Boolean,
    message: String,
    /** Поставщик отказал из-за своего лимита: до [retryAfter] обращаться к нему незачем. */
    val rateLimited: Boolean = false,
    val retryAfter: Duration? = null,
    /** Поставщик не принимает наш запрос из-за ключа, адреса или модели: пока это не исправят, он не отвечает. */
    val isMisconfigured: Boolean = false,
) : RuntimeException(message)

class ProviderLimitReached(
    provider: String,
) : RuntimeException("Daily limit of provider $provider is spent")

class MenuUnavailable(
    message: String,
) : RuntimeException(message)

class QuotaExceeded(
    message: String = "Daily generation quota exhausted",
) : RuntimeException(message)
