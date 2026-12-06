package dev.andre.nutritionist.recipe.domain.service

import com.budgetntr.proto.recipe.v1.WeekMenu
import dev.andre.nutritionist.recipe.domain.model.CatalogProduct
import dev.andre.nutritionist.recipe.domain.model.GeneratedMealPlan
import dev.andre.nutritionist.recipe.domain.model.MealPlanRequest
import dev.andre.nutritionist.recipe.domain.model.MenuRequest
import dev.andre.nutritionist.recipe.domain.validator.MenuValidator
import dev.andre.nutritionist.recipe.infrastructure.llm.InvalidMenu
import dev.andre.nutritionist.recipe.infrastructure.llm.LlmClient
import dev.andre.nutritionist.recipe.infrastructure.llm.LlmRoute
import dev.andre.nutritionist.recipe.infrastructure.llm.MenuUnavailable
import dev.andre.nutritionist.recipe.infrastructure.llm.ProviderFailure
import dev.andre.nutritionist.recipe.infrastructure.llm.ProviderLimitReached
import dev.andre.nutritionist.recipe.infrastructure.llm.QuotaExceeded
import dev.andre.nutritionist.recipe.infrastructure.llm.prompt.MealPlanPromptBuilder
import io.github.resilience4j.circuitbreaker.CallNotPermittedException
import io.github.resilience4j.circuitbreaker.CircuitBreaker
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import io.github.resilience4j.kotlin.circuitbreaker.executeSuspendFunction
import io.github.resilience4j.kotlin.timelimiter.executeSuspendFunction
import io.github.resilience4j.retry.RetryRegistry
import io.github.resilience4j.timelimiter.TimeLimiter
import kotlinx.coroutines.delay
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.concurrent.TimeoutException

@Component
class ResilientMenuGenerator(
    private val client: LlmClient,
    private val validator: MenuValidator,
    private val promptBuilder: MealPlanPromptBuilder,
    private val breakers: CircuitBreakerRegistry,
    retries: RetryRegistry,
    private val timeout: TimeLimiter,
    private val usage: ProviderUsage = ProviderUsage.UNLIMITED,
) {
    private val maxAttempts = retries.retry("llm").retryConfig.maxAttempts

    suspend fun generate(
        request: MenuRequest,
        products: List<CatalogProduct>,
        traceparent: String?,
        releaseAttempt: suspend () -> Unit,
        reserveAttempt: suspend () -> Unit,
    ): WeekMenu {
        val prompt = promptBuilder.buildWeekMenuPrompt(request, products)
        return answer(releaseAttempt, reserveAttempt) { llm ->
            validator.validate(promptBuilder.restoreIds(llm.generate(prompt, traceparent), products), request, products)
        }
    }

    suspend fun generateMealPlan(
        request: MealPlanRequest,
        products: List<CatalogProduct>,
        traceparent: String?,
        releaseAttempt: suspend () -> Unit,
        reserveAttempt: suspend () -> Unit,
    ): GeneratedMealPlan {
        val prompt = promptBuilder.buildMealPlanPrompt(request, products)
        return answer(releaseAttempt, reserveAttempt) { llm ->
            validator.validateMealPlan(promptBuilder.restoreIds(llm.generate(prompt, traceparent), products), request, products)
        }
    }

    /**
     * Спрашивает поставщиков по очереди. Неудачный уходит в конец очереди, отказавший из-за лимита или с
     * неисправимой ошибкой в этом запросе больше не участвует. Время ограничено: телефон ждёт ответ не вечно.
     */
    private suspend fun <T> answer(
        releaseAttempt: suspend () -> Unit,
        reserveAttempt: suspend () -> Unit,
        call: suspend (LlmClient) -> T,
    ): T {
        val queue = ArrayDeque(client.routes())
        val started = System.nanoTime()
        // mutable by design: state of one pass over the providers.
        var made = 0
        var failure: Exception? = null
        var previous: LlmRoute? = null
        while (made < maxAttempts && queue.isNotEmpty() && Duration.ofNanos(System.nanoTime() - started) < BUDGET) {
            val route = queue.removeFirst()
            if (usage.isBlocked(route.name)) continue
            if (route === previous) delay(RETRY_PAUSE_MILLIS * made)
            try {
                return breaker(route).executeSuspendFunction {
                    reserveAttempt()
                    releasingUnanswered(releaseAttempt) {
                        if (!usage.acquire(route.name, route.dailyLimit)) throw ProviderLimitReached(route.name)
                        limiter(route).executeSuspendFunction { call(route.client) }
                    }
                }
            } catch (spent: QuotaExceeded) {
                // Лимит кончился на повторе: пользователь получает запасное блюдо, а не отказ.
                if (made == 0) throw spent
                break
            } catch (limit: ProviderLimitReached) {
                failure = failure ?: MenuUnavailable(limit.message.orEmpty())
                continue
            } catch (open: CallNotPermittedException) {
                failure = open
                continue
            } catch (refused: ProviderFailure) {
                failure = refused
                if (refused.isMisconfigured) {
                    // Сломанный поставщик не должен отнимать попытки у рабочих: его откладывают на час.
                    usage.block(route.name, MISCONFIGURED_BLOCK)
                    continue
                }
                if (refused.rateLimited) {
                    usage.block(route.name, refused.retryAfter ?: DEFAULT_BLOCK)
                } else if (refused.retryable) {
                    queue.addLast(route)
                }
            } catch (slow: TimeoutException) {
                failure = slow
                queue.addLast(route)
            } catch (invalid: InvalidMenu) {
                failure = invalid
                queue.addLast(route)
            }
            made++
            previous = route
        }
        throw failure ?: MenuUnavailable("No LLM provider is available now")
    }

    private fun breaker(route: LlmRoute): CircuitBreaker {
        val name = if (route.name == LlmRoute.PRIMARY) PRIMARY_BREAKER else "$PRIMARY_BREAKER-${route.name}"
        val patience = route.timeout ?: return breakers.circuitBreaker(name)
        // Медленному от природы поставщику (своя модель на ПК) долгий ответ не засчитывается как сбой.
        return breakers.circuitBreaker(name) {
            CircuitBreakerConfig.from(breakers.defaultConfig).slowCallDurationThreshold(patience).build()
        }
    }

    private fun limiter(route: LlmRoute): TimeLimiter = route.timeout?.let { TimeLimiter.of(it) } ?: timeout

    /**
     * Попытка без ответа модели не расходует дневной лимит: пользователь ничего не получил, токены не потрачены.
     * Невалидное меню остаётся учтённым, потому что модель на него отвечала.
     */
    private suspend fun <T> releasingUnanswered(
        releaseAttempt: suspend () -> Unit,
        call: suspend () -> T,
    ): T =
        try {
            call()
        } catch (failure: ProviderFailure) {
            releaseAttempt()
            throw failure
        } catch (failure: ProviderLimitReached) {
            releaseAttempt()
            throw failure
        } catch (failure: TimeoutException) {
            releaseAttempt()
            throw failure
        }

    private companion object {
        const val PRIMARY_BREAKER = "llm"
        const val RETRY_PAUSE_MILLIS = 250L
        val DEFAULT_BLOCK: Duration = Duration.ofMinutes(10)
        val MISCONFIGURED_BLOCK: Duration = Duration.ofHours(1)

        /** После этого срока новый поставщик уже не спрашивается: приложение ждёт ответ 65 секунд. */
        val BUDGET: Duration = Duration.ofSeconds(40)
    }
}
