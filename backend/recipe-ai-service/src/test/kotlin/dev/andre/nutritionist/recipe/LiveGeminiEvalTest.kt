package dev.andre.nutritionist.recipe

import dev.andre.nutritionist.recipe.config.RecipeProperties
import dev.andre.nutritionist.recipe.domain.model.CatalogProduct
import dev.andre.nutritionist.recipe.domain.model.MealPlanRequest
import dev.andre.nutritionist.recipe.domain.model.ProductId
import dev.andre.nutritionist.recipe.domain.model.TargetNutrition
import dev.andre.nutritionist.recipe.domain.model.TargetPeriod
import dev.andre.nutritionist.recipe.domain.model.WeightGoal
import dev.andre.nutritionist.recipe.domain.service.CatalogCandidate
import dev.andre.nutritionist.recipe.domain.service.ProductPreselector
import dev.andre.nutritionist.recipe.domain.validator.MenuValidator
import dev.andre.nutritionist.recipe.infrastructure.llm.GeminiLlmClient
import dev.andre.nutritionist.recipe.infrastructure.llm.prompt.MealPlanPromptBuilder
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper
import java.io.File
import java.net.http.HttpClient
import java.time.Duration

/**
 * Настоящие запросы к модели на продуктах из начального каталога: что отправляется, что приходит
 * и проходит ли ответ проверку сервера. Запускается только с `-PaiEval`; ключ берётся из переменной
 * `GEMINI_API_KEY` или из файла `.env.ai` в корне проекта и никуда не выводится.
 */
@Tag("live-ai")
class LiveGeminiEvalTest {
    private class Scenario(
        val name: String,
        val request: MealPlanRequest,
        val limit: Int = ProductPreselector.LIMIT,
    )

    private val json = JsonMapper.builder().build()
    private val root = File("../..")

    @Test
    fun `ask the real model and write a report`(): Unit =
        runBlocking {
            val key = apiKey()
            assumeTrue(key.isNotBlank(), "No Gemini key: set GEMINI_API_KEY or put it into .env.ai")
            val settings =
                RecipeProperties(
                    llmApiKey = key,
                    model = System.getenv("RECIPE_LLM_MODEL")?.takeIf { it.isNotBlank() } ?: "gemini-2.5-flash",
                    llmTimeout = Duration.ofSeconds(60),
                )
            val meters = SimpleMeterRegistry()
            val prompts = MealPlanPromptBuilder(json)
            val validator = MenuValidator(json, settings)
            val catalog = seedCatalog()
            val report = StringBuilder("# Ответы модели ${settings.model}\n\nПродуктов в начальном каталоге: ${catalog.size}.\n")

            HttpClient.newHttpClient().use { http ->
                val client = GeminiLlmClient(http, json, settings, meters)
                for (scenario in scenarios()) {
                    val request = scenario.request
                    val products =
                        ProductPreselector.select(
                            catalog,
                            emptySet(),
                            request.userNote,
                            request.maxBudgetMinor,
                            scenario.limit,
                        )
                    val prompt = prompts.buildMealPlanPrompt(request, products)
                    val before = tokens(meters)
                    val started = System.currentTimeMillis()
                    report.append("\n## ${scenario.name}\n\n")
                    report.append("- продуктов в запросе: ${products.size}, символов: ${prompt.length}\n")
                    try {
                        val answer = client.generate(prompt, null)
                        val after = tokens(meters)
                        report.append("- токены: вход ${after.first - before.first}, ответ ${after.second - before.second}\n")
                        report.append("- время: ${System.currentTimeMillis() - started} мс\n")
                        val plan = validator.validateMealPlan(answer, request, products)
                        report.append(
                            "- проверка сервера пройдена: ${plan.totalNutrition.calories.toInt()} ккал " +
                                "(цель ${request.targetNutrition.calories.toInt()}), " +
                                "${plan.estimatedCostMinor / 100} ₽ (бюджет ${request.maxBudgetMinor / 100})\n",
                        )
                        plan.meals.forEach { meal ->
                            val parts = meal.ingredients.joinToString { "${it.name} ${it.grams} г" }
                            report.append("  - ${meal.type.name.removePrefix("MEAL_TYPE_")}: ${meal.title} — $parts\n")
                        }
                        report.append("\n<details><summary>Ответ модели</summary>\n\n```json\n$answer\n```\n</details>\n")
                    } catch (failure: Exception) {
                        // Отказ проверки или модели тоже результат: он записывается, остальные сценарии идут дальше.
                        report.append("- не получилось: ${failure.javaClass.simpleName}: ${failure.message?.replace(key, "***")}\n")
                    }
                }
            }
            val file = File("build/ai-eval/report.md").apply { parentFile.mkdirs() }
            file.writeText(report.toString())
            println("AI report: ${file.absolutePath}")
        }

    private fun scenarios(): List<Scenario> {
        fun day(
            goal: WeightGoal?,
            note: String = "",
        ) = MealPlanRequest(
            period = TargetPeriod.DAY,
            targetNutrition = TargetNutrition(2000.0, 120.0, 65.0, 230.0),
            maxBudgetMinor = 50_000,
            userNote = note,
            goal = goal,
        )
        val dinner =
            MealPlanRequest(
                period = TargetPeriod.DINNER,
                targetNutrition = TargetNutrition(600.0, 40.0, 20.0, 60.0),
                maxBudgetMinor = 25_000,
                userNote = "без молока, больше овощей",
                goal = WeightGoal.MAINTAIN,
            )
        return listOf(
            Scenario("День, похудение, с образцом", day(WeightGoal.LOSE_WEIGHT)),
            Scenario("День, без цели и образца", day(null)),
            Scenario("День, похудение, 80 продуктов", day(WeightGoal.LOSE_WEIGHT), limit = 80),
            Scenario("Ужин с пожеланием", dinner),
        )
    }

    private fun tokens(meters: SimpleMeterRegistry): Pair<Long, Long> {
        fun count(direction: String) = meters.counter("recipe.llm.tokens", "direction", direction).count().toLong()
        return count("input") to count("output")
    }

    private fun apiKey(): String =
        System.getenv("GEMINI_API_KEY")?.trim()?.takeIf { it.isNotEmpty() }
            ?: File(root, ".env.ai")
                .takeIf { it.isFile }
                ?.readLines()
                ?.firstOrNull { it.trim().startsWith("GEMINI_API_KEY=") }
                ?.substringAfter('=')
                ?.trim()
                ?.trim('"', '\'')
                .orEmpty()

    /** Начальные продукты и средние цены из каталога: те же значения получает свежий сервер. */
    private fun seedCatalog(): List<CatalogCandidate> {
        val data = File(root, "backend/catalog-price-service/src/main/resources/db/changelog/data")

        fun rows(name: String) =
            File(data, name)
                .readLines()
                .drop(1)
                .filter { it.isNotBlank() }
                .map { it.split(',') }
        // Цены в файле за килограмм, серверу нужны копейки за 100 г.
        val prices =
            rows("initial_prices.csv")
                .groupBy({ it[1] }, { it[3].toDouble() })
                .mapValues { (_, values) -> (values.average() * 10).toLong() }
        return rows("initial_products.csv").mapNotNull { row ->
            val price = prices[row[0]] ?: return@mapNotNull null
            CatalogCandidate(
                CatalogProduct(
                    id = ProductId(row[0]),
                    name = row[1],
                    caloriesPer100g = row[4].toDouble(),
                    proteinsPer100g = row[5].toDouble(),
                    fatsPer100g = row[6].toDouble(),
                    carbsPer100g = row[7].toDouble(),
                    pricePer100gMinor = price,
                ),
                category = row[3],
            )
        }
    }
}
