package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.model.ContentVisibility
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import dev.andre.nutritionist.domain.model.MenuDraft
import dev.andre.nutritionist.domain.repository.MenuDraftStore
import dev.andre.nutritionist.domain.repository.RecipeRepository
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
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant

class AiRecipeCommandsFlowHandler(
    private val generate: GenerateBudgetMenuUseCase,
    private val catalog: CatalogRepository,
    private val logRecipe: LogRecipeToDiaryUseCase,
    private val profileRepository: ProfileRepository? = null,
    private val userIdProvider: UserIdProvider? = null,
    private val recipeCatalog: RecipeCatalogRepository? = null,
    private val mealPlans: MealPlanRepository? = null,
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
    private val drafts: MenuDraftStore? = null,
    private val savedRecipes: RecipeRepository? = null,
) : CommandsFlowHandler<AiRecipeCommand, AiRecipeEvent> {
    /** Сначала рецепт сохраняется: на несуществующий блюдо плана ссылаться не может. */
    /** Блюда добавляются по одному: при сбое возвращаются только недобавленные. */
    private suspend fun addMenuToPlan(command: AiRecipeCommand.AddMenuToPlan): AiRecipeEvent {
        // mutable by design: dishes that are not in the plan yet
        val remaining = command.days.map { it.meals.toMutableList() }
        return try {
            command.days.forEachIndexed { index, day ->
                for (meal in day.meals) {
                    addToPlan(
                        meal,
                        MealPlanPlacement(setOf(command.planId), meal.mealType, command.dayNumbers[index]),
                    )
                    remaining[index].remove(meal)
                }
            }
            AiRecipeEvent.Internal.PlanAddedToDiary
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AiRecipeEvent.Internal.PlanSaveFailed(remaining.map { it.toList() }, failure)
        }
    }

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
                AiRecipeCommand.LoadDraft -> userIdProvider?.getUserId()
                    ?.let { drafts?.load(it) }
                    ?.let { emit(AiRecipeEvent.Internal.DraftLoaded(it)) }
                // Следующая команда не должна оборвать запись черновика на середине.
                is AiRecipeCommand.SaveDraft -> withContext(NonCancellable) { storeDraft(command.draft) }
                is AiRecipeCommand.Generate -> flow<AiRecipeEvent> {
                    val prompt = command.prompt
                    val params = generationParams(prompt)
                    val period = prompt.planPeriod
                    val days = if (period == null) 1 else prompt.planDates.size.takeIf { it > 0 } ?: period.days
                    val rejected = command.excludedTitles.map(::normalizedTitle).toSet()
                    val generated = (1..days).fold(emptyList<GeneratedDay>()) { previousDays, day ->
                        emit(AiRecipeEvent.Internal.ProgressUpdated(
                            if (period == null) "Подбираем ингредиенты…" else "Генерируем день $day из $days…",
                            (day - 1f) / days,
                        ))
                        val shownTitles = (command.excludedTitles + previousDays.flatMap { it.meals }.map { it.title })
                            .distinct()
                            .takeLast(AiRecipePrompt.MAX_EXCLUDED_TITLES)
                        previousDays + generateDay(prompt, params, day, days, shownTitles, rejected)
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
                is AiRecipeCommand.RegenerateDay -> flow<AiRecipeEvent> {
                    val days = command.prompt.planDates.size.coerceAtLeast(command.day + 1)
                    val generated = generateDay(
                        prompt = command.prompt,
                        params = generationParams(command.prompt),
                        day = command.day + 1,
                        days = days,
                        shownTitles = command.excludedTitles,
                        rejected = command.excludedTitles.map(::normalizedTitle).toSet(),
                    )
                    emit(AiRecipeEvent.Internal.DayRegenerated(command.day, generated.meals, generated.isTemplate))
                }.catch { emit(AiRecipeEvent.Internal.DayRegenerationFailed(it)) }.collect { emit(it) }
                is AiRecipeCommand.GenerateSlot -> flow<AiRecipeEvent> {
                    // Одно блюдо — один запрос к ИИ: остальной день не трогается.
                    val single = command.prompt.copy(
                        planPeriod = null,
                        planDates = emptyList(),
                        mealType = command.mealType,
                        targetCalories = command.calories,
                        fitRemaining = false,
                        manualNutrition = emptyMap(),
                        // Пожелание к этому блюду идёт первым: по нему сервер подбирает и продукты.
                        query = listOf(command.note.trim(), command.prompt.query).filter(String::isNotBlank).joinToString(". "),
                        dietaryPreference = command.preference.ifBlank { command.prompt.dietaryPreference },
                    )
                    val generated = generateDay(
                        prompt = single,
                        params = generationParams(single),
                        day = 1,
                        days = 1,
                        shownTitles = command.excludedTitles,
                        rejected = command.excludedTitles.map(::normalizedTitle).toSet(),
                    )
                    emit(AiRecipeEvent.Internal.SlotGenerated(command.day, command.replaceMeal, generated.meals.first().copy(mealType = command.mealType)))
                }.catch { emit(AiRecipeEvent.Internal.DayRegenerationFailed(it)) }.collect { emit(it) }
                is AiRecipeCommand.AddPlanToDiary -> {
                    val result = addPlanToDiary(command.days)
                    // Окно закрывается сразу после успеха, поэтому черновик убирается до сообщения о нём.
                    if (result == AiRecipeEvent.Internal.PlanAddedToDiary) {
                        withContext(NonCancellable) { storeDraft(null) }
                    }
                    emit(result)
                }
                is AiRecipeCommand.AddMenuToPlan -> emit(addMenuToPlan(command))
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
                        logRecipe(stored(recipe), weight / recipe.servingsCount.coerceAtLeast(1), command.mealType, Instant.fromEpochMilliseconds(command.dateEpochMs)).getOrThrow()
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

    private suspend fun storeDraft(draft: MenuDraft?) {
        val userId = userIdProvider?.getUserId() ?: return
        if (draft == null) drafts?.clear(userId) else drafts?.save(userId, draft)
    }

    /** Свои и избранные рецепты с устройства: выбрать блюдо можно и без сети. */
    private suspend fun ownDishes(): List<Recipe> {
        val userId = userIdProvider?.getUserId()
        val own = recipeCatalog?.observeMyRecipes()?.firstOrNull().orEmpty()
            .filter { it.authorId == null || it.authorId == userId }
        val saved = savedRecipes?.observeSavedRecipes()?.firstOrNull().orEmpty()
        return (own + saved).distinctBy { it.id }.sortedBy { it.title.lowercase() }
    }

    private suspend fun generationParams(prompt: AiRecipePrompt): GenerateBudgetMenuParams {
        val nutrition = prompt.nutritionTarget
        val budget = if (prompt.targetBudgetRub == AiRecipePrompt.NO_BUDGET_LIMIT) {
            AiRecipePrompt.MAX_SUPPORTED_BUDGET_RUB
        } else {
            prompt.targetBudgetRub
        }
        val profile = userIdProvider?.getUserId()
            ?.let { profileRepository?.observeProfile(it)?.firstOrNull() }
        return GenerateBudgetMenuParams(
            period = if (prompt.planPeriod != null) TargetPeriod.DAY else when (prompt.mealType) {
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
            regionId = profile?.regionId,
            goal = profile?.goalType,
        )
    }

    /** Один день меню или одно блюдо; повтор уже показанного набора запрашивается заново. */
    private suspend fun generateDay(
        prompt: AiRecipePrompt,
        params: GenerateBudgetMenuParams,
        day: Int,
        days: Int,
        shownTitles: List<String>,
        rejected: Set<String>,
    ): GeneratedDay {
        val isSingle = prompt.planPeriod == null
        val baseNote = listOf(
            prompt.query,
            prompt.dietaryPreference,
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
                val checked = if (isSingle) candidate.meals.take(1) else candidate.meals
                checked.any { normalizedTitle(it.title) !in rejected }
            }
        } ?: error("Не удалось подобрать другой вариант")
        val meals = if (isSingle) {
            listOf(withIngredientPrices(plan.meals.first(), params.regionId).let {
                it.copy(instructions = it.instructions ?: plan.cookingInstructions)
            })
        } else {
            plan.meals
        }
        return GeneratedDay(meals, isTemplate = plan.source == MenuSource.FALLBACK)
    }

    /** Каждое блюдо пишется в свой день на полдень: время приёма пищи пользователь не выбирал. */
    private suspend fun addPlanToDiary(days: List<PlannedDay>): AiRecipeEvent {
        val remaining = days.map { it.meals.toMutableList() }
        return try {
            days.forEachIndexed { index, planned ->
                val noon = planned.date.atTime(NOON_HOUR, 0).toInstant(timeZone)
                planned.meals.forEach { recipe ->
                    logRecipe(stored(recipe), portionGrams(recipe), recipe.mealType, noon).getOrThrow()
                    remaining[index].remove(recipe)
                }
            }
            AiRecipeEvent.Internal.PlanAddedToDiary
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AiRecipeEvent.Internal.PlanSaveFailed(remaining.map { it.toList() }, failure)
        }
    }

    /** Сгенерированного блюда ещё нигде нет: без сохранения запись дневника открылась бы без состава. */
    private suspend fun stored(recipe: Recipe): Recipe {
        val repository = recipeCatalog ?: return recipe
        if (ownDishes().any { it.id == recipe.id }) return recipe
        return repository.saveRecipe(recipe.copy(visibility = ContentVisibility.PRIVATE), create = true).getOrThrow()
    }

    private fun portionGrams(recipe: Recipe): Double {
        val weight = recipe.totalWeightGrams.takeIf { it > 0 } ?: recipe.ingredients.sumOf { it.weightGrams }
        return weight / recipe.servingsCount.coerceAtLeast(1)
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

    private data class GeneratedDay(val meals: List<Recipe>, val isTemplate: Boolean)

    private companion object {
        const val GENERATION_ATTEMPTS = 3
        const val NOON_HOUR = 12
    }
}
