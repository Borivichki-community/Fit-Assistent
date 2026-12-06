package dev.andre.nutritionist.recipe.infrastructure.llm

import dev.andre.nutritionist.recipe.config.RecipeProperties
import io.micrometer.core.instrument.MeterRegistry
import kotlinx.coroutines.future.await
import org.slf4j.LoggerFactory
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

class GeminiLlmClient(
    private val http: HttpClient,
    private val json: JsonMapper,
    private val settings: RecipeProperties,
    metrics: MeterRegistry,
) : LlmClient {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val inputTokens = metrics.counter("recipe.llm.tokens", "direction", "input")
    private val outputTokens = metrics.counter("recipe.llm.tokens", "direction", "output")
    private val cost = metrics.summary("recipe.llm.request.cost.usd")
    private val attempts = metrics.counter("recipe.llm.attempts")

    override suspend fun generate(
        prompt: String,
        traceparent: String?,
    ): String {
        if (settings.llmApiKey.isBlank()) throw MenuUnavailable("LLM API key is unavailable")
        val payload =
            mapOf(
                "contents" to listOf(mapOf("parts" to listOf(mapOf("text" to prompt)))),
                "generationConfig" to
                    mapOf(
                        "responseMimeType" to "application/json",
                        "maxOutputTokens" to settings.llmMaxOutputTokens,
                    ),
            )
        val endpoint = "${settings.llmBaseUrl.trimEnd('/')}/v1beta/models/${settings.model}:generateContent"
        val request =
            HttpRequest
                .newBuilder(URI.create(endpoint))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", settings.llmApiKey)
                .apply { traceparent?.let { header("traceparent", it) } }
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)))
                .build()

        attempts.increment()
        val response =
            try {
                http.sendAsync(request, HttpResponse.BodyHandlers.ofString()).await()
            } catch (failure: IOException) {
                logger.warn("Gemini transport failed for model {} ({})", settings.model, failure.javaClass.simpleName)
                throw ProviderFailure(true, "LLM transport failure")
            }
        val status = response.statusCode()
        if (status != 200) {
            logger.warn("Gemini returned HTTP {} for model {}: {}", status, settings.model, describeError(response.body()))
            throw ProviderFailure(
                retryable = status == 408 || status in 500..599,
                message = "LLM HTTP $status",
                rateLimited = status == 429,
                isMisconfigured = status == 401 || status == 403 || status == 404,
            )
        }

        val body =
            try {
                json.readTree(response.body())
            } catch (_: JacksonException) {
                throw InvalidMenu("Provider returned malformed response")
            }
        recordUsage(body.path("usageMetadata"))
        val candidate = body.path("candidates").path(0)
        if (candidate.path("finishReason").asString("") != "STOP") throw InvalidMenu("LLM did not complete a menu")
        return candidate
            .path("content")
            .path("parts")
            .filterNot { it.path("thought").asBoolean(false) }
            .joinToString("") { it.path("text").asString("") }
            .takeIf { it.isNotBlank() && it.length <= 100_000 }
            ?: throw InvalidMenu("LLM returned empty or oversized menu")
    }

    /**
     * Причина отказа из тела ответа Google для лога: статус, код причины и текст.
     * Например, неверный ключ или недоступный регион. Ключ API из текста вырезается.
     */
    internal fun describeError(body: String): String {
        val error =
            try {
                json.readTree(body).path("error")
            } catch (_: JacksonException) {
                return "unreadable error body"
            }
        // У JsonNode есть свой map, поэтому элементы перебираются функцией Kotlin с другим именем.
        val reason =
            error
                .path("details")
                .firstNotNullOfOrNull { it.path("reason").asString("").takeIf(String::isNotBlank) }
        val description =
            listOfNotNull(error.path("status").asString(""), reason, error.path("message").asString(""))
                .filter { it.isNotBlank() }
                .joinToString(" | ")
                .ifBlank { return "no error details" }
        val redacted =
            if (settings.llmApiKey.isBlank()) description else description.replace(settings.llmApiKey, "***")
        return redacted.replace(lineBreaks, " ").take(MAX_ERROR_LENGTH)
    }

    private fun recordUsage(usage: JsonNode) {
        val input = usage.path("promptTokenCount").asLong(0).coerceAtLeast(0)
        val output =
            maxOf(
                usage.path("candidatesTokenCount").asLong(0) + usage.path("thoughtsTokenCount").asLong(0),
                usage.path("totalTokenCount").asLong(0) - input,
                0,
            )
        inputTokens.increment(input.toDouble())
        outputTokens.increment(output.toDouble())
        val inputPrice = settings.inputUsdPerMillion ?: return
        val outputPrice = settings.outputUsdPerMillion ?: return
        cost.record((inputPrice * input.toBigDecimal() + outputPrice * output.toBigDecimal()).movePointLeft(6).toDouble())
    }

    private companion object {
        const val MAX_ERROR_LENGTH = 300
        val lineBreaks = Regex("[\\r\\n]+")
    }
}

class InvalidMenu(
    message: String,
) : RuntimeException(message)
