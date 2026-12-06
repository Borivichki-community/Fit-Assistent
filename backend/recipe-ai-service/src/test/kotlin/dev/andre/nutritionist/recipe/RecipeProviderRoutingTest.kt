package dev.andre.nutritionist.recipe

import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.post
import com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration.options
import com.github.tomakehurst.wiremock.junit5.WireMockExtension
import dev.andre.nutritionist.recipe.config.LlmProviderSettings
import dev.andre.nutritionist.recipe.config.RecipeConfiguration
import dev.andre.nutritionist.recipe.config.RecipeProperties
import dev.andre.nutritionist.recipe.domain.model.CatalogProduct
import dev.andre.nutritionist.recipe.domain.model.MenuRequest
import dev.andre.nutritionist.recipe.domain.model.ProductId
import dev.andre.nutritionist.recipe.domain.service.ProviderUsage
import dev.andre.nutritionist.recipe.domain.service.ResilientMenuGenerator
import dev.andre.nutritionist.recipe.domain.validator.MenuValidator
import dev.andre.nutritionist.recipe.infrastructure.llm.InvalidMenu
import dev.andre.nutritionist.recipe.infrastructure.llm.LlmClient
import dev.andre.nutritionist.recipe.infrastructure.llm.LlmRoute
import dev.andre.nutritionist.recipe.infrastructure.llm.MenuUnavailable
import dev.andre.nutritionist.recipe.infrastructure.llm.OpenAiCompatibleClient
import dev.andre.nutritionist.recipe.infrastructure.llm.ProviderFailure
import dev.andre.nutritionist.recipe.infrastructure.llm.QuotaExceeded
import dev.andre.nutritionist.recipe.infrastructure.llm.RoutedLlmClient
import dev.andre.nutritionist.recipe.infrastructure.llm.prompt.MealPlanPromptBuilder
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import tools.jackson.databind.json.JsonMapper
import java.time.Duration

class RecipeProviderRoutingTest {
    @RegisterExtension
    @JvmField
    val wire = WireMockExtension.newInstance().options(options().dynamicPort()).build()

    private val json = JsonMapper.builder().build()
    private val configuration = RecipeConfiguration()
    private val settings = RecipeProperties(llmApiKey = "k", llmMaxAttempts = 3, llmRetryDelay = Duration.ofMillis(5))

    private class Usage(
        private val spent: Set<String> = emptySet(),
    ) : ProviderUsage {
        val acquired = mutableListOf<String>()
        val blocked = mutableMapOf<String, Duration>()

        override suspend fun isBlocked(provider: String) = provider in blocked

        override suspend fun acquire(
            provider: String,
            dailyLimit: Int?,
        ): Boolean {
            if (provider in spent) return false
            acquired.add(provider)
            return true
        }

        override suspend fun block(
            provider: String,
            duration: Duration,
        ) {
            blocked[provider] = duration
        }
    }

    private class Attempts {
        var used = 0
    }

    private fun answering(text: String) = LlmClient { _, _ -> text }

    private fun failing(failure: Exception) = LlmClient { _, _ -> throw failure }

    private fun generate(
        usage: ProviderUsage,
        attempts: Attempts,
        vararg routes: Pair<String, LlmClient>,
        limit: Int = 10,
    ) = runBlocking {
        val generator =
            ResilientMenuGenerator(
                RoutedLlmClient(routes.map { LlmRoute(it.first, it.second) }),
                MenuValidator(json, settings),
                MealPlanPromptBuilder(json),
                configuration.recipeCircuitBreakers(settings, SimpleMeterRegistry()),
                configuration.recipeRetries(settings),
                configuration.recipeTimeLimiter(settings),
                usage,
            )
        generator.generate(
            MenuRequest(600, 5000),
            listOf(PRODUCT),
            null,
            releaseAttempt = { attempts.used-- },
        ) {
            if (attempts.used >= limit) throw QuotaExceeded()
            attempts.used++
        }
    }

    @Test
    fun `a provider out of quota is blocked and the next one answers`() {
        val usage = Usage()
        val attempts = Attempts()
        val spent = ProviderFailure(false, "429", rateLimited = true, retryAfter = Duration.ofSeconds(30))

        val menu = generate(usage, attempts, "gemini" to failing(spent), "groq" to answering(RecipeLlmTest.menuJson("p1")))

        assertEquals(
            "rice-id",
            menu.daysList
                .first()
                .mealsList
                .first()
                .ingredientsList
                .first()
                .productId,
        )
        assertEquals(Duration.ofSeconds(30), usage.blocked["gemini"])
        assertEquals(listOf("gemini", "groq"), usage.acquired)
        assertEquals(1, attempts.used)
    }

    @Test
    fun `a misconfigured provider is set aside and does not use up the attempts`() {
        val usage = Usage()
        val attempts = Attempts()
        val broken = ProviderFailure(false, "404", isMisconfigured = true)
        val refused = ProviderFailure(false, "400")

        generate(
            usage,
            attempts,
            "cloudflare" to failing(broken),
            "gemini" to failing(refused),
            "groq" to failing(refused),
            "openrouter" to answering(RecipeLlmTest.menuJson("p1")),
        )

        assertEquals(Duration.ofHours(1), usage.blocked["cloudflare"])
        assertEquals(1, attempts.used)
    }

    @Test
    fun `a provider with a spent daily limit costs the user nothing`() {
        val usage = Usage(spent = setOf("gemini"))
        val attempts = Attempts()

        generate(
            usage,
            attempts,
            "gemini" to failing(IllegalStateException("not asked")),
            "groq" to answering(RecipeLlmTest.menuJson("p1")),
        )

        assertEquals(listOf("groq"), usage.acquired)
        assertEquals(1, attempts.used)
    }

    @Test
    fun `when nobody answers nothing is charged to the user`() {
        val attempts = Attempts()
        val refused = ProviderFailure(false, "400")

        assertThrows(ProviderFailure::class.java) { generate(Usage(), attempts, "gemini" to failing(refused), "groq" to failing(refused)) }
        assertEquals(0, attempts.used)
        assertThrows(MenuUnavailable::class.java) { generate(Usage(spent = setOf("gemini")), attempts, "gemini" to failing(refused)) }
        assertEquals(0, attempts.used)
    }

    @Test
    fun `the last attempt of the day falls back instead of reporting the limit`() {
        val attempts = Attempts()

        assertThrows(InvalidMenu::class.java) { generate(Usage(), attempts, "gemini" to answering("{}"), limit = 1) }
        assertEquals(1, attempts.used)
        assertThrows(QuotaExceeded::class.java) { generate(Usage(), attempts, "gemini" to answering("{}"), limit = 1) }
    }

    @Test
    fun `an open model answer is read without its reasoning and code marks`() {
        val answer = "<think>{не то}</think>```json\n${RecipeLlmTest.menuJson("p1")}\n```"
        wire.stubFor(
            post("/v1/chat/completions")
                .withHeader("Authorization", equalTo("Bearer key"))
                .withRequestBody(matchingJsonPath("$.max_tokens", equalTo("3000")))
                .willReturn(
                    okJson(
                        json.writeValueAsString(
                            mapOf("choices" to listOf(mapOf("finish_reason" to "stop", "message" to mapOf("content" to answer)))),
                        ),
                    ),
                ),
        )

        val text = openAi { client -> client.generate("prompt", null) }

        assertTrue(text.startsWith("{\"days\""), text.take(40))
        wire.verify(1, postRequestedFor(urlEqualTo("/v1/chat/completions")))
    }

    @Test
    fun `a wrong address of an open provider is reported as a setup mistake`() {
        wire.stubFor(post("/v1/chat/completions").willReturn(aResponse().withStatus(404)))

        val failure = assertThrows(ProviderFailure::class.java) { openAi { client -> client.generate("prompt", null) } }

        assertTrue(failure.isMisconfigured)
        assertFalse(failure.rateLimited)
    }

    @Test
    fun `a withdrawn model of an open provider is reported as a setup mistake`() {
        wire.stubFor(post("/v1/chat/completions").willReturn(aResponse().withStatus(410)))

        val failure = assertThrows(ProviderFailure::class.java) { openAi { client -> client.generate("prompt", null) } }

        assertTrue(failure.isMisconfigured)
    }

    @Test
    fun `a rate limit of an open provider says how long to wait`() {
        wire.stubFor(post("/v1/chat/completions").willReturn(aResponse().withStatus(429).withHeader("retry-after", "120")))

        val failure = assertThrows(ProviderFailure::class.java) { openAi { client -> client.generate("prompt", null) } }

        assertTrue(failure.rateLimited)
        assertFalse(failure.retryable)
        assertEquals(Duration.ofSeconds(120), failure.retryAfter)
    }

    private fun openAi(call: suspend (LlmClient) -> String): String =
        configuration.llmHttpClient().use { http ->
            val provider =
                LlmProviderSettings("groq", "${wire.baseUrl()}/v1", "model", apiKey = "key", maxOutputTokens = 3000, jsonMode = true)
            runBlocking { call(OpenAiCompatibleClient(http, json, provider, SimpleMeterRegistry())) }
        }

    private companion object {
        val PRODUCT = CatalogProduct(ProductId("rice-id"), "Рис", 200.0, pricePer100gMinor = 150)
    }
}
