package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.calculator.ProductPriceCalculator
import dev.andre.nutritionist.domain.model.MealPlan
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.MenuSource
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Recipe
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
import dev.andre.nutritionist.domain.calculator.RecipeNutritionCalculator
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.repository.MealPlanRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import dev.andre.nutritionist.domain.usecase.PlaceFoodInMealPlansUseCase
import dev.andre.nutritionist.domain.usecase.PlannedFood
import dev.andre.nutritionist.domain.usecase.PlannedFoodSource

class AiRecipeCommandsFlowHandler(
    private val generate: GenerateBudgetMenuUseCase,
    private val catalog: CatalogRepository,
    private val logRecipe: LogRecipeToDiaryUseCase,
    private val profileRepository: ProfileRepository? = null,
    private val userIdProvider: UserIdProvider? = null,
    private val recipeCatalog: RecipeCatalogRepository? = null,
    private val mealPlans: MealPlanRepository? = null,
) : CommandsFlowHandler<AiRecipeCommand, AiRecipeEvent> {
    /** Сначала рецепт сохраняется: на несуществующий блюдо плана ссылаться не может. */
    private suspend fun addToPlan(recipe: Recipe, placement: MealPlanPlacement) {
        val userId = requireNotNull(userIdProvider?.getUserId()) { "Войдите в аккаунт, чтобы менять планы" }
        val catalogOfRecipes = requireNotNull(recipeCatalog) { "Сохранение рецептов недоступно" }
        val plans = requireNotNull(mealPlans) { "Планы питания недоступны" }
        val saved = catalogOfRecipes.saveRecipe(recipe).getOrThrow()
        val totalWeight = recipe.totalWeightGrams.takeIf { it > 0 } ?: recipe.ingredients.sumOf { it.weightGrams }
        val grams = totalWeight / recipe.servingsCount.coerceAtLeast(1)
        val per100g = recipe.nutrition.takeIf { it != NutritionFacts.ZERO }
            ?: RecipeNutritionCalculator.calculatePer100g(recipe.ingredients)
        PlaceFoodInMealPlansUseCase(plans)(
            userId = userId,
            food = PlannedFood(
                source = PlannedFoodSource.Recipe(saved.id),
                name = recipe.title,
                grams = grams,
                nutrition = RecipeNutritionCalculator.calculatePortion(per100g, grams),
                cost = RecipeNutritionCalculator.calculatePortionCost(recipe.estimatedCost, totalWeight, grams),
            ),
            placement = placement,
        ).getOrThrow()
    }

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
                    val profile = userIdProvider?.getUserId()
                        ?.let { profileRepository?.observeProfile(it)?.firstOrNull() }
                    val regionId: RegionId? = profile?.regionId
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
                        goal = profile?.goalType,
                    )
                    flow<AiRecipeEvent> {
                        val days = period?.days ?: 1
                        val rejected = command.excludedTitles.map(::normalizedTitle).toSet()
                        val generated = (1..days).fold(emptyList<GeneratedDay>()) { previousDays, day ->
                            emit(AiRecipeEvent.Internal.ProgressUpdated(
                                if (period == null) "Подбираем ингредиенты…" else "Генерируем день $day из $days…",
                                (day - 1f) / days,
                            ))
                            val shownTitles = (command.excludedTitles + previousDays.flatMap { it.meals }.map { it.title })
                                .distinct()
                                .takeLast(AiRecipePrompt.MAX_EXCLUDED_TITLES)
                            val baseNote = listOf(prompt.query, prompt.dietaryPreference,
                                if (days > 1) "Меню на день $day из $days. Сделай его разнообразным." else "",
                            ).filter(String::isNotBlank).joinToString(" ")
                            val plan = (1..GENERATION_ATTEMPTS).firstNotNullOfOrNull { attempt ->
                                val note = if (attempt == 1) baseNote else "$baseNote Вариант $attempt. Подбери другой состав."
                                var result: MealPlan? = null // mutable by design: collect the final streamed plan
                                generate(params.copy(userNote = note, excludedTitles = shownTitles)).getOrThrow()
                                    .collect { progress ->
                                        if (progress is MenuGenerationProgress.Completed) result = progress.plan
                                    }
                                result?.takeIf { candidate ->
                                    // Одно блюдо должно быть новым; в дневном меню достаточно, чтобы не повторился весь набор.
                                    val checked = if (period == null) candidate.meals.take(1) else candidate.meals
                                    checked.any { normalizedTitle(it.title) !in rejected }
                                }
                            } ?: error("Не удалось подобрать другой вариант")
                            val meals = if (period == null) {
                                listOf(withIngredientPrices(plan.meals.first(), regionId).let {
                                    it.copy(instructions = it.instructions ?: plan.cookingInstructions)
                                })
                            } else {
                                plan.meals
                            }
                            previousDays + GeneratedDay(meals, isTemplate = plan.source == MenuSource.FALLBACK)
                        }
                        if (period == null) {
                            val single = generated.single()
                            emit(AiRecipeEvent.Internal.RecipeGenerated(single.meals.single(), single.isTemplate))
                        } else {
                            emit(AiRecipeEvent.Internal.PlanGenerated(
                                days = generated.map { it.meals },
                                templateDays = generated.mapIndexedNotNull { index, day -> (index + 1).takeIf { day.isTemplate } },
                            ))
                        }
                    }.catch { emit(AiRecipeEvent.Internal.GenerationFailed(it)) }.collect { emit(it) }
                }
                is AiRecipeCommand.AddRecipeToPlan -> {
                    val event = try {
                        addToPlan(command.recipe, command.placement)
                        AiRecipeEvent.Internal.RecipeAddedToPlan
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        AiRecipeEvent.Internal.SaveFailed(failure)
                    }
                    emit(event)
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
    private fun normalizedTitle(title: String): String = title.trim().lowercase()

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

    private data class GeneratedDay(val meals: List<Recipe>, val isTemplate: Boolean)

    private companion object {
        const val GENERATION_ATTEMPTS = 3
    }
}
