package dev.andre.nutritionist.recipe.domain.service

import com.budgetntr.proto.recipe.v1.MenuSource
import com.budgetntr.proto.recipe.v1.WeekMenu
import dev.andre.nutritionist.recipe.config.RecipeProperties
import dev.andre.nutritionist.recipe.domain.model.CURRENCY
import dev.andre.nutritionist.recipe.domain.model.CatalogProduct
import dev.andre.nutritionist.recipe.domain.model.GeneratedMealPlan
import dev.andre.nutritionist.recipe.domain.model.MENU_VERSION
import dev.andre.nutritionist.recipe.domain.model.MealPlanRequest
import dev.andre.nutritionist.recipe.domain.model.MenuRequest
import dev.andre.nutritionist.recipe.domain.model.RequestContext
import dev.andre.nutritionist.recipe.domain.model.UserId
import dev.andre.nutritionist.recipe.domain.model.digest
import dev.andre.nutritionist.recipe.domain.validator.MenuValidator
import dev.andre.nutritionist.recipe.infrastructure.grpc.client.CatalogClient
import dev.andre.nutritionist.recipe.infrastructure.llm.InvalidMenu
import dev.andre.nutritionist.recipe.infrastructure.llm.MenuUnavailable
import dev.andre.nutritionist.recipe.infrastructure.llm.ProviderFailure
import dev.andre.nutritionist.recipe.infrastructure.redis.RedisMenuStore
import io.github.resilience4j.circuitbreaker.CallNotPermittedException
import io.grpc.StatusException
import io.grpc.StatusRuntimeException
import io.micrometer.core.instrument.MeterRegistry
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import tools.jackson.databind.json.JsonMapper
import java.util.concurrent.TimeoutException

@Service
class RecipeMenuService(
    private val catalog: CatalogClient,
    private val generator: ResilientMenuGenerator,
    private val validator: MenuValidator,
    private val store: RedisMenuStore,
    private val settings: RecipeProperties,
    private val json: JsonMapper,
    private val meters: MeterRegistry,
    private val readyDishes: ReadyDishSource = ReadyDishSource.NONE,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    suspend fun generate(
        request: MenuRequest,
        context: RequestContext,
    ): WeekMenu =
        serveOrFallback(request) {
            val products = catalog.candidates(request, context)
            val key = resultKey(request, context.user, products)
            val cached = store.read(key)
            if (cached != null) {
                cached.withSource(MenuSource.MENU_SOURCE_CACHE)
            } else {
                val menu = generateFresh(request, context, products)
                store.write(key, menu, settings.cacheTtl)
                if (request.isTypical) store.write(fallbackKey(request), menu, settings.fallbackTtl)
                menu.withSource(MenuSource.MENU_SOURCE_GENERATED)
            }
        }.also { meters.counter("recipe.menu.responses", "source", it.summary.source.name).increment() }

    suspend fun generateMealPlan(
        request: MealPlanRequest,
        context: RequestContext,
    ): GeneratedMealPlan {
        val products = catalog.candidatesForMealPlan(request, context)
        val key = mealPlanKey(request, context.user, products)
        val cached = store.readMealPlan(key)
        if (cached != null) {
            return cached.copy(source = MenuSource.MENU_SOURCE_CACHE)
        }
        return try {
            if (!settings.hasLlm) throw MenuUnavailable("LLM API key is unavailable")
            val generated =
                generator.generateMealPlan(
                    request,
                    products,
                    context.traceparent,
                    releaseAttempt = { store.releaseAttempt(context.user) },
                ) {
                    store.reserveAttempt(context.user)
                }
            store.writeMealPlan(key, generated, settings.cacheTtl)
            generated.copy(source = MenuSource.MENU_SOURCE_GENERATED)
        } catch (failure: Exception) {
            if (!isDependencyFailure(failure)) throw failure
            logFallback("meal plan", failure)
            fallbackMealPlan(request, products, context)
        }.also { meters.counter("recipe.mealplan.responses", "source", it.source.name).increment() }
    }

    /** Запасное меню без ИИ. Недоступные готовые блюда или цены лишь делают его проще. */
    private suspend fun fallbackMealPlan(
        request: MealPlanRequest,
        products: List<CatalogProduct>,
        context: RequestContext,
    ): GeneratedMealPlan {
        val dishes = optional("ready dishes") { readyDishes.dishes() }.orEmpty()
        val prices = optional("catalog prices") { catalog.knownPrices(request.regionId, context) }.orEmpty()
        return FallbackPlanner(request, products, prices + products.associate { it.id.raw to it.pricePer100gMinor }, dishes).plan()
    }

    private suspend fun <T> optional(
        what: String,
        load: suspend () -> T,
    ): T? =
        try {
            load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            logger.warn("Fallback menu goes without {}: {}", what, failure.javaClass.simpleName)
            null
        }

    suspend fun warmup(request: MenuRequest) {
        require(request.isTypical)
        val key = fallbackKey(request)
        if (store.read(key) != null || !store.beginWarmup(key)) return
        val context = RequestContext(UserId("recipe-warmup"))
        val products = catalog.candidates(request, context)
        val menu = generateFresh(request, context, products)
        store.write(key, menu, settings.fallbackTtl)
    }

    private suspend fun generateFresh(
        request: MenuRequest,
        context: RequestContext,
        products: List<CatalogProduct>,
    ): WeekMenu {
        if (!settings.hasLlm) throw MenuUnavailable("LLM API key is unavailable")
        return generator.generate(
            request,
            products,
            context.traceparent,
            releaseAttempt = { store.releaseAttempt(context.user) },
        ) {
            store.reserveAttempt(context.user)
        }
    }

    /** Без этой записи отказ ИИ не виден: пользователь получает шаблон, а вызов считается успешным. */
    private fun logFallback(
        target: String,
        failure: Exception,
    ) {
        logger.warn("Serving fallback {} because of {}: {}", target, failure.javaClass.simpleName, failure.message)
    }

    private suspend fun serveOrFallback(
        request: MenuRequest,
        operation: suspend () -> WeekMenu,
    ): WeekMenu {
        try {
            return operation()
        } catch (failure: Exception) {
            if (!isDependencyFailure(failure)) throw failure
            logFallback("week menu", failure)
            val cached = if (request.isTypical) store.read(fallbackKey(request)) else null
            if (cached != null &&
                cached.summary.currency == CURRENCY &&
                cached.summary.estimatedCostMinor in 0..request.weeklyBudgetMinor &&
                cached.daysList.all { validator.withinCalorieRange(it.calories, request.dailyCalories) }
            ) {
                return cached.withSource(MenuSource.MENU_SOURCE_FALLBACK)
            }
            throw MenuUnavailable("No menu available for these parameters")
        }
    }

    private fun resultKey(
        request: MenuRequest,
        user: UserId,
        products: List<CatalogProduct>,
    ): String {
        val canonical =
            listOf(
                MENU_VERSION,
                settings.model,
                settings.calorieTolerance,
                user.raw,
                request.dailyCalories,
                request.weeklyBudgetMinor,
                request.excluded.map { it.raw }.sorted(),
                request.preferred.map { it.raw },
                products.map { listOf(it.id.raw, it.name, it.caloriesPer100g, it.pricePer100gMinor) },
            )
        return "recipe:result:${digest(json.writeValueAsString(canonical))}"
    }

    private fun mealPlanKey(
        request: MealPlanRequest,
        user: UserId,
        products: List<CatalogProduct>,
    ): String {
        val canonical =
            listOf(
                MENU_VERSION,
                settings.model,
                user.raw,
                request.period.name,
                request.targetNutrition,
                request.userNote,
                request.regionId,
                request.currency,
                request.maxBudgetMinor,
                request.preferredProducts.sorted(),
                request.excludedProducts.sorted(),
                request.excludedTitles.sorted(),
                request.goal?.name,
                request.mealTargets.map { listOf(it.meal.name, it.calories) },
                products.map { listOf(it.id.raw, it.name, it.caloriesPer100g, it.pricePer100gMinor) },
            )
        return "recipe:mealplan:${digest(json.writeValueAsString(canonical))}"
    }

    private fun fallbackKey(request: MenuRequest): String =
        "recipe:fallback:${digest("$MENU_VERSION/${settings.model}/${request.dailyCalories}/${request.weeklyBudgetMinor}")}"

    private fun WeekMenu.withSource(source: MenuSource): WeekMenu = toBuilder().setSummary(summary.toBuilder().setSource(source)).build()

    companion object {
        private const val BREAKFAST_SHARE = 0.25
        private const val LUNCH_SHARE = 0.35
        private const val DINNER_SHARE = 0.30
        private const val SNACK_SHARE = 0.10
        private const val FALLBACK_MIN_PROTEINS = 5.0

        internal fun isDependencyFailure(error: Exception): Boolean =
            error is MenuUnavailable || error is ProviderFailure || error is InvalidMenu || error is TimeoutException ||
                error is CallNotPermittedException || error is StatusException || error is StatusRuntimeException
    }
}
