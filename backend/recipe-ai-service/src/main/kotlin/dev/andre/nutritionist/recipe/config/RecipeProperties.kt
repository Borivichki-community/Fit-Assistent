package dev.andre.nutritionist.recipe.config

import dev.andre.nutritionist.recipe.infrastructure.llm.LlmRoute
import org.springframework.boot.context.properties.ConfigurationProperties
import java.math.BigDecimal
import java.nio.file.Path
import java.time.Duration

@ConfigurationProperties("recipe")
class RecipeProperties(
    val catalogTarget: String = "localhost:9192",
    val catalogPlaintext: Boolean = false,
    val catalogCaFile: Path? = null,
    val catalogDeadline: Duration = Duration.ofSeconds(2),
    val profileTarget: String = "localhost:9090",
    val profilePlaintext: Boolean = false,
    val profileDeadline: Duration = Duration.ofSeconds(2),
    val model: String = "gemini-2.5-flash",
    val llmBaseUrl: String = "https://generativelanguage.googleapis.com",
    val llmApiKey: String = "",
    val llmTimeout: Duration = Duration.ofSeconds(12),
    val llmMaxAttempts: Int = 2,
    val llmRetryDelay: Duration = Duration.ofMillis(250),
    val llmMaxOutputTokens: Int = 8192,
    val breakerWindow: Int = 10,
    val breakerMinCalls: Int = 5,
    val breakerOpenFor: Duration = Duration.ofSeconds(30),
    val calorieTolerance: Double = 0.10,
    /** Сколько запросов к модели в день достаётся одному человеку, повторы и «другой вариант» тоже. */
    val dailyAttemptLimit: Int = 10,
    /** Сколько запросов в день делает весь сервис ко всем поставщикам вместе. */
    val llmDailyLimit: Int = 1_000,
    val geminiDailyLimit: Int = 450,
    /** Порядок обращения к поставщикам; не настроенные пропускаются. */
    val llmOrder: List<String> = listOf("ollama", LlmRoute.PRIMARY, "groq", "cloudflare", "openrouter", "custom"),
    val providers: List<LlmProviderSettings> = emptyList(),
    val catalogCacheTtl: Duration = Duration.ofMinutes(5),
    val cacheTtl: Duration = Duration.ofHours(24),
    val fallbackTtl: Duration = Duration.ofDays(2),
    val warmupTargets: List<String> = emptyList(),
    val inputUsdPerMillion: BigDecimal? = null,
    val outputUsdPerMillion: BigDecimal? = null,
) {
    val hasLlm: Boolean
        get() = llmApiKey.isNotBlank() || providers.any { it.isEnabled }

    init {
        require(catalogDeadline.toMillis() > 0 && llmTimeout.toMillis() > 0 && llmRetryDelay.toMillis() > 0)
        require(profileDeadline.toMillis() > 0)
        require(llmMaxAttempts in 1..3 && llmMaxOutputTokens in 1024..16_384)
        require(breakerMinCalls in 1..breakerWindow && breakerOpenFor.toMillis() > 0)
        require(calorieTolerance in 0.0..0.2 && dailyAttemptLimit > 0)
        require(llmDailyLimit > 0 && geminiDailyLimit > 0 && !catalogCacheTtl.isNegative)
        require(cacheTtl.toSeconds() > 0 && fallbackTtl.toSeconds() > 0 && warmupTargets.size <= 25)
        require(listOfNotNull(inputUsdPerMillion, outputUsdPerMillion).all { it.signum() >= 0 })
    }
}

/** Дополнительный поставщик модели. Включён, когда задан адрес и, если он нужен, ключ. */
class LlmProviderSettings(
    val name: String,
    val baseUrl: String = "",
    val model: String = "",
    val apiKey: String = "",
    val requiresKey: Boolean = true,
    val dailyLimit: Int = 100,
    val maxOutputTokens: Int = 4096,
    val jsonMode: Boolean = false,
    val reasoningEffort: String = "",
    val timeout: Duration? = null,
) {
    init {
        require(name.isNotBlank() && dailyLimit >= 0 && maxOutputTokens in 512..16_384)
    }

    // У Cloudflare номер аккаунта входит в адрес: без него адрес неполный.
    val isEnabled: Boolean
        get() =
            baseUrl.isNotBlank() && "/accounts//" !in baseUrl && model.isNotBlank() && dailyLimit > 0 &&
                (!requiresKey || apiKey.isNotBlank())
}
