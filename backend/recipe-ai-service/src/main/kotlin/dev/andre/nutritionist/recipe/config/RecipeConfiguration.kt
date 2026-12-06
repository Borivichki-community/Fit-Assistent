package dev.andre.nutritionist.recipe.config

import dev.andre.nutritionist.recipe.infrastructure.llm.GeminiLlmClient
import dev.andre.nutritionist.recipe.infrastructure.llm.InvalidMenu
import dev.andre.nutritionist.recipe.infrastructure.llm.LlmClient
import dev.andre.nutritionist.recipe.infrastructure.llm.LlmRoute
import dev.andre.nutritionist.recipe.infrastructure.llm.MenuUnavailable
import dev.andre.nutritionist.recipe.infrastructure.llm.OpenAiCompatibleClient
import dev.andre.nutritionist.recipe.infrastructure.llm.ProviderFailure
import dev.andre.nutritionist.recipe.infrastructure.llm.ProviderLimitReached
import dev.andre.nutritionist.recipe.infrastructure.llm.QuotaExceeded
import dev.andre.nutritionist.recipe.infrastructure.llm.RoutedLlmClient
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics
import io.github.resilience4j.retry.RetryConfig
import io.github.resilience4j.retry.RetryRegistry
import io.github.resilience4j.timelimiter.TimeLimiter
import io.github.resilience4j.timelimiter.TimeLimiterConfig
import io.grpc.Grpc
import io.grpc.InsecureChannelCredentials
import io.grpc.ManagedChannel
import io.grpc.TlsChannelCredentials
import io.micrometer.core.instrument.MeterRegistry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.slf4j.LoggerFactory
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import tools.jackson.databind.json.JsonMapper
import java.net.http.HttpClient
import java.time.Clock
import java.time.Duration
import java.util.concurrent.TimeoutException

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RecipeProperties::class)
@EnableScheduling
class RecipeConfiguration {
    @Bean(destroyMethod = "shutdownNow")
    fun catalogChannel(settings: RecipeProperties): ManagedChannel {
        val credentials =
            if (settings.catalogPlaintext) {
                InsecureChannelCredentials.create()
            } else {
                val builder = TlsChannelCredentials.newBuilder()
                settings.catalogCaFile?.let { builder.trustManager(it.toFile()) }
                builder.build()
            }
        return Grpc.newChannelBuilder(settings.catalogTarget, credentials).build()
    }

    @Bean(destroyMethod = "shutdownNow")
    fun profileChannel(settings: RecipeProperties): ManagedChannel {
        val credentials =
            if (settings.profilePlaintext) {
                InsecureChannelCredentials.create()
            } else {
                TlsChannelCredentials.create()
            }
        return Grpc.newChannelBuilder(settings.profileTarget, credentials).build()
    }

    @Bean(destroyMethod = "close")
    fun llmHttpClient(): HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build()

    @Bean(destroyMethod = "")
    fun recipeIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Bean
    fun recipeClock(): Clock = Clock.systemUTC()

    @Bean
    fun llmClient(
        http: HttpClient,
        json: JsonMapper,
        settings: RecipeProperties,
        meters: MeterRegistry,
    ): LlmClient {
        val gemini =
            settings.llmApiKey.takeIf { it.isNotBlank() }?.let {
                LlmRoute(LlmRoute.PRIMARY, GeminiLlmClient(http, json, settings, meters), settings.geminiDailyLimit)
            }
        val others =
            settings.providers.filter { it.isEnabled }.map {
                LlmRoute(it.name, OpenAiCompatibleClient(http, json, it, meters), it.dailyLimit, it.timeout)
            }
        val routes =
            (listOfNotNull(gemini) + others).sortedBy { route ->
                settings.llmOrder.indexOf(route.name).takeIf { it >= 0 } ?: settings.llmOrder.size
            }
        LoggerFactory.getLogger(javaClass).info("LLM providers in order: {}", routes.joinToString { it.name }.ifEmpty { "none" })
        return RoutedLlmClient(routes)
    }

    @Bean
    fun recipeCircuitBreakers(
        settings: RecipeProperties,
        meters: MeterRegistry,
    ): CircuitBreakerRegistry {
        val config =
            CircuitBreakerConfig
                .custom()
                .slidingWindowSize(settings.breakerWindow)
                .minimumNumberOfCalls(settings.breakerMinCalls)
                .failureRateThreshold(50f)
                .slowCallDurationThreshold(settings.llmTimeout.dividedBy(2))
                .slowCallRateThreshold(75f)
                .waitDurationInOpenState(settings.breakerOpenFor)
                .permittedNumberOfCallsInHalfOpenState(2)
                .ignoreExceptions(QuotaExceeded::class.java, MenuUnavailable::class.java, ProviderLimitReached::class.java)
                .build()
        return CircuitBreakerRegistry.of(config).also { TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(it).bindTo(meters) }
    }

    @Bean
    fun recipeRetries(settings: RecipeProperties): RetryRegistry =
        RetryRegistry.of(
            RetryConfig
                .custom<Any>()
                .maxAttempts(settings.llmMaxAttempts)
                .intervalFunction { attempt -> settings.llmRetryDelay.toMillis() * (1L shl (attempt - 1)) }
                .retryOnException { failure ->
                    failure is InvalidMenu || failure is TimeoutException || (failure is ProviderFailure && failure.retryable)
                }.build(),
        )

    @Bean
    fun recipeTimeLimiter(settings: RecipeProperties): TimeLimiter =
        TimeLimiter.of("llm", TimeLimiterConfig.custom().timeoutDuration(settings.llmTimeout).build())
}
