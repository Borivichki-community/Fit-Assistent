package dev.andre.nutritionist.recipe.infrastructure.llm

import dev.andre.nutritionist.recipe.config.LlmProviderSettings
import io.micrometer.core.instrument.MeterRegistry
import kotlinx.coroutines.future.await
import org.slf4j.LoggerFactory
import tools.jackson.core.JacksonException
import tools.jackson.databind.json.JsonMapper
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** Поставщик с интерфейсом «chat completions», как у OpenAI: Groq, OpenRouter, Cloudflare, Ollama и платные. */
class OpenAiCompatibleClient(
    private val http: HttpClient,
    private val json: JsonMapper,
    private val provider: LlmProviderSettings,
    metrics: MeterRegistry,
) : LlmClient {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val attempts = metrics.counter("recipe.llm.provider.attempts", "provider", provider.name)
    private val inputTokens = metrics.counter("recipe.llm.tokens", "direction", "input")
    private val outputTokens = metrics.counter("recipe.llm.tokens", "direction", "output")

    override suspend fun generate(
        prompt: String,
        traceparent: String?,
    ): String {
        val payload =
            buildMap<String, Any> {
                put("model", provider.model)
                put("messages", listOf(mapOf("role" to "user", "content" to prompt)))
                put("max_tokens", provider.maxOutputTokens)
                if (provider.jsonMode) put("response_format", mapOf("type" to "json_object"))
                if (provider.reasoningEffort.isNotBlank()) put("reasoning_effort", provider.reasoningEffort)
            }
        val request =
            HttpRequest
                .newBuilder(URI.create("${provider.baseUrl.trimEnd('/')}/chat/completions"))
                .header("Content-Type", "application/json")
                .apply {
                    if (provider.apiKey.isNotBlank()) header("Authorization", "Bearer ${provider.apiKey}")
                    traceparent?.let { header("traceparent", it) }
                }.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)))
                .build()

        attempts.increment()
        val response =
            try {
                http.sendAsync(request, HttpResponse.BodyHandlers.ofString()).await()
            } catch (failure: IOException) {
                logger.warn("LLM {} transport failed ({})", provider.name, failure.javaClass.simpleName)
                throw ProviderFailure(true, "LLM transport failure")
            }
        val status = response.statusCode()
        if (status != 200) {
            logger.warn("LLM {} returned HTTP {}: {}", provider.name, status, describe(response.body()))
            val retryAfter =
                response
                    .headers()
                    .firstValue("retry-after")
                    .map { it.toDoubleOrNull() }
                    .orElse(null)
                    ?.let { Duration.ofSeconds(it.toLong().coerceAtLeast(1)) }
            throw ProviderFailure(
                retryable = status == 408 || status in 500..599,
                message = "LLM HTTP $status",
                rateLimited = status == 429 || status == 402,
                retryAfter = retryAfter,
                isMisconfigured = status in MISCONFIGURED,
            )
        }

        val body =
            try {
                json.readTree(response.body())
            } catch (_: JacksonException) {
                throw InvalidMenu("Provider returned malformed response")
            }
        val usage = body.path("usage")
        inputTokens.increment(
            usage
                .path("prompt_tokens")
                .asLong(0)
                .coerceAtLeast(0)
                .toDouble(),
        )
        outputTokens.increment(
            usage
                .path("completion_tokens")
                .asLong(0)
                .coerceAtLeast(0)
                .toDouble(),
        )
        val choice = body.path("choices").path(0)
        if (choice.path("finish_reason").asString("") == "length") throw InvalidMenu("LLM did not complete a menu")
        return jsonObject(choice.path("message").path("content").asString(""))
            ?: throw InvalidMenu("LLM returned empty or oversized menu")
    }

    /** Открытые модели окружают ответ рассуждениями и разметкой кода: берётся сам объект JSON. */
    private fun jsonObject(content: String): String? {
        val answer = content.substringAfterLast("</think>")
        val start = answer.indexOf('{')
        val end = answer.lastIndexOf('}')
        return if (start < 0 || end <= start || answer.length > MAX_ANSWER_LENGTH) null else answer.substring(start, end + 1)
    }

    private fun describe(body: String): String {
        val text = if (provider.apiKey.isBlank()) body else body.replace(provider.apiKey, "***")
        return text.replace(Regex("[\\r\\n]+"), " ").take(MAX_ERROR_LENGTH)
    }

    private companion object {
        const val MAX_ERROR_LENGTH = 300

        /** Неверный ключ, адрес или модель (410 — модель снята с поддержки). */
        val MISCONFIGURED = setOf(401, 403, 404, 410)
        const val MAX_ANSWER_LENGTH = 100_000
    }
}
