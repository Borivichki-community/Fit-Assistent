package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.calculator.ProductPriceCalculator
import dev.andre.nutritionist.domain.model.MealPlan
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.TargetPeriod
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.usecase.GenerateBudgetMenuUseCase
import dev.andre.nutritionist.domain.usecase.GenerateBudgetMenuParams
import dev.andre.nutritionist.domain.usecase.LogRecipeToDiaryUseCase
import dev.andre.nutritionist.domain.usecase.MenuGenerationProgress
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository

class AiRecipeCommandsFlowHandler(
    private val generate: GenerateBudgetMenuUseCase,
    private val catalog: CatalogRepository,
    private val logRecipe: LogRecipeToDiaryUseCase,
    private val profileRepository: ProfileRepository? = null,
    private val userIdProvider: UserIdProvider? = null,
) : CommandsFlowHandler<AiRecipeCommand, AiRecipeEvent> {
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun handle(commands: Flow<AiRecipeCommand>): Flow<AiRecipeEvent> =
        commands.transformLatest { command ->
            when (command) {
                AiRecipeCommand.Cancel -> Unit
                is AiRecipeCommand.Generate -> {
                    val prompt = command.prompt
                    val nutrition = prompt.nutritionTarget
                    val budget = if (prompt.targetBudgetRub == AiRecipePrompt.NO_BUDGET_LIMIT) {
                        AiRecipePrompt.MAX_SUPPORTED_BUDGET_RUB
                    } else {
                        prompt.targetBudgetRub
                    }
                    val regionId: RegionId? = userIdProvider?.getUserId()
                        ?.let { profileRepository?.observeProfile(it)?.firstOrNull() }
                        ?.regionId
                    val period = prompt.planPeriod
                    val params = GenerateBudgetMenuParams(
                        period = if (period != null) TargetPeriod.DAY else when (prompt.mealType) {
                            MealType.BREAKFAST -> TargetPeriod.BREAKFAST
                            MealType.LUNCH -> TargetPeriod.LUNCH
                            MealType.DINNER -> TargetPeriod.DINNER
                            MealType.SNACK -> TargetPeriod.SNACK
                        },
                        targetCalories = nutrition.calories,
                        targetProteinsGrams = nutrition.proteins,
                        targetFatsGrams = nutrition.fats,
                        targetCarbsGrams = nutrition.carbs,
                        maxBudget = Money.fromRubles(budget.toDouble()),
                        regionId = regionId,
                    )
                    flow<AiRecipeEvent> {
                        val days = period?.days ?: 1
                        val generated = (1..days).map { day ->
                            emit(AiRecipeEvent.Internal.ProgressUpdated(
                                if (period == null) "Подбираем ингредиенты…" else "Генерируем день $day из $days…",
                                (day - 1f) / days,
                            ))
                            val excluded = command.excludedTitles.map { it.trim().lowercase() }.toSet()
                            val diversity = command.excludedTitles.distinct().takeLast(15)
                                .takeIf { it.isNotEmpty() }
                                ?.joinToString(prefix = "Предложи другие блюда. Исключи: ").orEmpty()
                            val baseNote = listOf(prompt.query, prompt.dietaryPreference, diversity,
                                if (days > 1) "Меню на день $day из $days. Сделай его разнообразным." else "",
                            ).filter(String::isNotBlank).joinToString(" ")
                            val plan = (1..3).firstNotNullOfOrNull { attempt ->
                                val note = if (attempt == 1) baseNote else "$baseNote Вариант $attempt. Подбери другой состав."
                                var result: MealPlan? = null // mutable by design: collect the final streamed plan
                                generate(params.copy(userNote = note)).getOrThrow().collect { progress ->
                                    if (progress is MenuGenerationProgress.Completed) result = progress.plan
                                }
                                result?.takeIf { candidate ->
                                    candidate.meals.isNotEmpty() && candidate.meals.none { it.title.trim().lowercase() in excluded }
                                }
                            } ?: error("Не удалось подобрать другой вариант")
                            if (period == null) {
                                listOf(withIngredientPrices(plan.meals.first(), regionId).let {
                                    it.copy(instructions = it.instructions ?: plan.cookingInstructions)
                                })
                            } else {
                                plan.meals
                            }
                        }
                        if (period == null) emit(AiRecipeEvent.Internal.RecipeGenerated(generated.single().single()))
                        else emit(AiRecipeEvent.Internal.PlanGenerated(generated))
                    }.catch { emit(AiRecipeEvent.Internal.GenerationFailed(it)) }.collect { emit(it) }
                }
                is AiRecipeCommand.AddRecipeToDiary -> {
                    val recipe = command.recipe
                    val weight = recipe.totalWeightGrams.takeIf { it > 0 } ?: recipe.ingredients.sumOf { it.weightGrams }
                    val record = try {
                        logRecipe(recipe, weight / recipe.servingsCount.coerceAtLeast(1), command.mealType, Instant.fromEpochMilliseconds(command.dateEpochMs)).getOrThrow()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        emit(AiRecipeEvent.Internal.SaveFailed(failure))
                        return@transformLatest
                    }
                    emit(AiRecipeEvent.Internal.RecipeAddedToDiary(record))
                }
            }
        }
    private suspend fun withIngredientPrices(
        recipe: dev.andre.nutritionist.domain.model.Recipe,
        regionId: RegionId?,
    ): dev.andre.nutritionist.domain.model.Recipe {
        val ids = recipe.ingredients.mapNotNull { it.productId }.distinct()
        if (ids.isEmpty()) return recipe
        val prices = catalog.getAveragePriceItems(ids, regionId = regionId).getOrElse {
            if (it is CancellationException) throw it
            emptyMap()
        }
        return recipe.copy(ingredients = recipe.ingredients.map { ingredient ->
            val price = ingredient.productId?.let(prices::get)
            val computed = price?.let { ProductPriceCalculator.calculatePortionCost(it, ingredient.weightGrams) }
            ingredient.copy(cost = ingredient.cost ?: computed)
        })
    }
}
