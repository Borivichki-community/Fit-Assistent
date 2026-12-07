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
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.andre.nutritionist.domain.model.MenuDraft
import dev.andre.nutritionist.domain.repository.MenuDraftStore
import dev.andre.nutritionist.domain.repository.RecipeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.calculator.RecipeNutritionCalculator
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.usecase.EatenFood
import dev.andre.nutritionist.domain.usecase.GenerationAllowance
import dev.andre.nutritionist.domain.usecase.GenerationAllowanceCalculator
import dev.andre.nutritionist.presentation.formatters.DateFormatter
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
    private val diary: DiaryRepository? = null,
    private val writeTarget: dev.andre.nutritionist.domain.coaching.DiaryWriteTarget? = null,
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

    /** Новая команда отменяет прежнюю; предпросмотр остатка идёт отдельно и генерацию не прерывает. */
    override fun handle(commands: Flow<AiRecipeCommand>): Flow<AiRecipeEvent> = channelFlow {
        var current: Job? = null // mutable by design: the command being executed
        var preview: Job? = null // mutable by design: the allowance being counted
        commands.collect { command ->
            if (command is AiRecipeCommand.LoadAllowance) {
                preview?.cancel()
                preview = launch { send(previewAllowance(command)) }
            } else {
                current?.cancelAndJoin()
                current = launch { execute(command).collect { send(it) } }
            }
        }
    }

    private fun execute(command: AiRecipeCommand): Flow<AiRecipeEvent> = flow {
            when (command) {
                is AiRecipeCommand.LoadAllowance -> Unit
                AiRecipeCommand.Cancel -> Unit
                AiRecipeCommand.LoadDraft -> userIdProvider?.getUserId()
                    ?.let { drafts?.load(it) }
                    ?.let { emit(AiRecipeEvent.Internal.DraftLoaded(it)) }
                // Следующая команда не должна оборвать запись черновика на середине.
                is AiRecipeCommand.SaveDraft -> withContext(NonCancellable) { storeDraft(command.draft) }
                is AiRecipeCommand.Generate -> flow<AiRecipeEvent> {
                    val prompt = command.prompt
                    val period = prompt.planPeriod
                    val days = if (period == null) 1 else prompt.planDates.size.takeIf { it > 0 } ?: period.days
                    val rejected = command.excludedTitles.map(::normalizedTitle).toSet()
                    val nothingFor = mutableListOf<String>() // mutable by design: why some days stay empty
                    val generated = (1..days).fold(emptyList<GeneratedDay>()) { previousDays, day ->
                        emit(AiRecipeEvent.Internal.ProgressUpdated(
                            if (period == null) "Подбираем ингредиенты…" else "Генерируем день $day из $days…",
                            (day - 1f) / days,
                        ))
                        val shownTitles = (command.excludedTitles + previousDays.flatMap { it.meals }.map { it.title })
                            .distinct()
                            .takeLast(AiRecipePrompt.MAX_EXCLUDED_TITLES)
                        previousDays + when (val request = generationRequest(prompt, command.days.getOrNull(day - 1))) {
                            is GenerationRequest.Ready ->
                                generateDay(prompt, request.params, day, days, shownTitles, rejected)
                            is GenerationRequest.Nothing -> {
                                nothingFor += request.reason
                                GeneratedDay(emptyList(), isTemplate = false)
                            }
                        }
                    }
                    if (nothingFor.size == days) throw DomainError.ValidationError("allowance", nothingFor.first())
                    if (period == null) {
                        val single = generated.single()
                        emit(AiRecipeEvent.Internal.RecipeGenerated(single.meals.single(), single.isTemplate, single.parts))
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
                        params = generationRequest(command.prompt, command.target).orThrow(),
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
                    val request = generationRequest(
                        prompt = single,
                        day = command.target,
                        planned = command.planned,
                        // Калории слота не выходят за то, что в нём ещё не набрано.
                        capCalories = command.calories.takeIf { command.prompt.fitRemaining },
                    )
                    val generated = generateDay(
                        prompt = single,
                        params = request.orThrow(),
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
                        // Каждое блюдо приёма пищи попадает в план отдельной записью.
                        (command.parts.ifEmpty { listOf(command.recipe) }).forEach { addToPlan(it, command.placement) }
                        AiRecipeEvent.Internal.RecipeAddedToPlan
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        AiRecipeEvent.Internal.SaveFailed(failure)
                    }
                    emit(event)
                }
                is AiRecipeCommand.AddRecipeToDiary -> {
                    // Несколько блюд приёма пищи записываются в дневник каждое отдельной записью.
                    val dishes = command.parts.ifEmpty { listOf(command.recipe) }
                    val records = try {
                        dishes.map { recipe ->
                            val weight = recipe.totalWeightGrams.takeIf { it > 0 } ?: recipe.ingredients.sumOf { it.weightGrams }
                            logRecipe(
                                stored(recipe),
                                weight / recipe.servingsCount.coerceAtLeast(1),
                                command.mealType,
                                Instant.fromEpochMilliseconds(command.dateEpochMs),
                            ).getOrThrow()
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        emit(AiRecipeEvent.Internal.SaveFailed(failure))
                        return@flow
                    }
                    val record = records.last()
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

    /** Что уже известно о дне: норма и бюджет из профиля и еда, которая в нём лежит. */
    private data class DayContext(
        val profile: Profile?,
        val goal: NutritionFacts?,
        val dailyBudget: Money?,
        val eaten: List<EatenFood>,
    )

    private sealed interface GenerationRequest {
        data class Ready(val params: GenerateBudgetMenuParams) : GenerationRequest

        /** Подбирать нечего: норма или бюджет уже набраны. */
        data class Nothing(val reason: String) : GenerationRequest

        fun orThrow(): GenerateBudgetMenuParams = when (this) {
            is Ready -> params
            is Nothing -> throw DomainError.ValidationError("allowance", reason)
        }
    }

    private suspend fun dayContext(day: AiGenerationDay?): DayContext {
        // Тренер подбирает блюдо клиенту: остаток считается по нормам и дню клиента, а не тренера.
        writeTarget?.current?.value?.takeIf { day?.planId == null }?.let { client ->
            return DayContext(profile = null, goal = client.goal, dailyBudget = client.dailyBudget, eaten = client.eaten)
        }
        val userId = userIdProvider?.getUserId()
        val own = userId?.let { profileRepository?.observeProfile(it)?.firstOrNull() }
        val plan = day?.planId?.let { id -> mealPlans?.getCachedMealPlans()?.getOrNull()?.firstOrNull { it.id == id } }
        // Меню для клиента тренера не меряется нормой и бюджетом самого тренера.
        val isForClient = plan?.clientId != null && plan.clientId != userId
        val profile = own.takeUnless { isForClient }
        val goal = profile?.nutritionGoal?.takeIf { it.targetCalories > 0 }?.let {
            NutritionFacts(it.targetCalories.toDouble(), it.targetProteinsGrams, it.targetFatsGrams, it.targetCarbsGrams)
        }
        val dailyBudget = profile?.weeklyBudget?.takeIf { it > 0 }?.let { Money.fromRubles(it / DAYS_IN_WEEK) }
        val eaten = when {
            day == null -> emptyList()
            day.planId != null -> plan?.days?.firstOrNull { it.dayNumber == day.dayNumber }?.items.orEmpty()
                .map { EatenFood(it.mealSlot, it.nutrition, it.estimatedCost) }
            else -> {
                val noon = day.date.atTime(NOON_HOUR, 0).toInstant(timeZone).toEpochMilliseconds()
                val (start, end) = DateFormatter.dayRangeEpochMs(noon, timeZone)
                diary?.observeDailyRecords(start, end)?.firstOrNull().orEmpty()
                    .map { EatenFood(it.mealType, it.nutrition, it.cost) }
            }
        }
        return DayContext(own, goal, dailyBudget, eaten)
    }

    private fun allowance(prompt: AiRecipePrompt, context: DayContext, eaten: List<EatenFood>): GenerationAllowance {
        val goal = context.goal ?: NutritionFacts.ZERO
        return if (prompt.planPeriod != null) {
            GenerationAllowanceCalculator.forDay(goal, context.dailyBudget, eaten)
        } else {
            GenerationAllowanceCalculator.forMeal(goal, context.dailyBudget, eaten, prompt.mealType)
        }
    }

    private suspend fun generationRequest(
        prompt: AiRecipePrompt,
        day: AiGenerationDay?,
        planned: List<Recipe> = emptyList(),
        capCalories: Int? = null,
    ): GenerationRequest {
        val context = dayContext(day)
        val eaten = context.eaten + planned.map(::asEaten)
        val allowance = allowance(prompt, context, eaten)
        val isDay = prompt.planPeriod != null
        val isManual = prompt.manualNutrition.values.any { it.isNotBlank() }
        val isFitted = context.goal != null && prompt.fitRemaining && !isManual
        if (isFitted) {
            if (isDay && allowance.meals.isEmpty()) return GenerationRequest.Nothing("Норма этого дня уже набрана")
            if (!isDay && allowance.nutrition.calories < MIN_MEAL_CALORIES) {
                return GenerationRequest.Nothing("Норма этого приёма пищи уже набрана. Задайте калории вручную")
            }
        }
        val capped = capCalories?.takeIf { context.goal != null && allowance.nutrition.calories >= MIN_MEAL_CALORIES }
        val nutrition = when {
            capped != null -> allowance.nutrition.copy(calories = minOf(capped.toDouble(), allowance.nutrition.calories))
            isFitted -> allowance.nutrition
            else -> prompt.copy(fitted = null).nutritionTarget
        }
        val budget = when (prompt.targetBudgetRub) {
            AiRecipePrompt.NO_BUDGET_LIMIT -> Money.fromRubles(AiRecipePrompt.MAX_SUPPORTED_BUDGET_RUB.toDouble())
            AiRecipePrompt.AUTO_BUDGET -> allowance.budget
                ?: Money.fromRubles(AiRecipePrompt.DEFAULT_BUDGET_RUB.toDouble())
            else -> Money.fromRubles(prompt.targetBudgetRub.toDouble())
        }
        if (budget.amountMinor < MIN_BUDGET_MINOR) {
            return GenerationRequest.Nothing("Бюджет на это уже потрачен. Выберите сумму вручную или «Без лимита»")
        }
        return GenerationRequest.Ready(
            GenerateBudgetMenuParams(
                period = if (isDay) TargetPeriod.DAY else when (prompt.mealType) {
                    MealType.BREAKFAST -> TargetPeriod.BREAKFAST
                    MealType.LUNCH -> TargetPeriod.LUNCH
                    MealType.DINNER -> TargetPeriod.DINNER
                    MealType.SNACK -> TargetPeriod.SNACK
                },
                targetCalories = nutrition.calories,
                targetProteinsGrams = nutrition.proteins,
                targetFatsGrams = nutrition.fats,
                targetCarbsGrams = nutrition.carbs,
                maxBudget = budget,
                regionId = context.profile?.regionId,
                goal = context.profile?.goalType,
                mealTargets = if (isDay && isFitted) allowance.meals else emptyList(),
            ),
        )
    }

    private suspend fun previewAllowance(command: AiRecipeCommand.LoadAllowance): AiRecipeEvent {
        val context = dayContext(command.day)
        val allowance = allowance(command.prompt, context, context.eaten)
        val isDay = command.prompt.planPeriod != null
        val isFull = context.goal != null &&
            if (isDay) allowance.meals.isEmpty() else allowance.nutrition.calories < MIN_MEAL_CALORIES
        return AiRecipeEvent.Internal.AllowanceLoaded(
            // Набранный приём пищи показывает нулевой остаток, а не полную норму слота.
            fitted = when {
                context.goal == null -> null
                isFull -> NutritionFacts.ZERO
                else -> allowance.nutrition
            },
            budgetRub = allowance.budget?.let { (it.amountMinor / 100).toInt() },
            note = when {
                !isFull -> null
                isDay -> "Норма этого дня уже набрана"
                else -> "Норма этого приёма пищи уже набрана"
            },
        )
    }

    /** Блюдо составленного меню занимает остаток одной своей порцией. */
    private fun asEaten(recipe: Recipe): EatenFood {
        val servings = recipe.servingsCount.coerceAtLeast(1)
        return EatenFood(
            recipe.mealType,
            recipe.nutrition * (portionGrams(recipe) / 100.0),
            Money.fromMinor(recipe.estimatedCost.amountMinor / servings),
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
                val checked = candidate.meals
                checked.any { normalizedTitle(it.title) !in rejected }
            }
        } ?: error("Не удалось подобрать другой вариант")
        var singleParts: List<Recipe> = emptyList() // mutable by design: отдельные блюда одного приёма пищи
        val meals = if (isSingle) {
            // Приём пищи из нескольких блюд (первое, второе, салат) в карточке слота показывается одним набором.
            val type = plan.meals.first().mealType
            val parts = plan.meals.filter { it.mealType == type }.map { withIngredientPrices(it, params.regionId) }
            listOf(DishCombiner.combine(parts).let { it.copy(instructions = it.instructions ?: plan.cookingInstructions) })
                .also { singleParts = parts.map(DishCombiner::withCost).takeIf { list -> list.size > 1 }.orEmpty() }
        } else {
            // Блюда приёмов пищи, которые уже набраны, в меню не попадают.
            val asked = params.mealTargets.map { it.mealType }.toSet()
            plan.meals.filter { asked.isEmpty() || it.mealType in asked }
        }
        return GeneratedDay(meals, isTemplate = plan.source == MenuSource.FALLBACK, parts = singleParts)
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
        val priced = DishCombiner.withCost(recipe)
        val saved = repository.saveRecipe(priced.copy(visibility = ContentVisibility.PRIVATE), create = true).getOrThrow()
        // Сервер при создании может не вернуть цену: без неё запись дневника и итог дня показывали 0 ₽.
        return if (saved.estimatedCost.amountMinor > 0L) saved else saved.copy(estimatedCost = priced.estimatedCost)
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

    private data class GeneratedDay(val meals: List<Recipe>, val isTemplate: Boolean, val parts: List<Recipe> = emptyList())

    private companion object {
        const val GENERATION_ATTEMPTS = 3
        const val NOON_HOUR = 12
        const val DAYS_IN_WEEK = 7.0
        const val MIN_MEAL_CALORIES = 50.0
        const val MAX_COMBINED_TITLE = 120
        const val NEW_LINE = "\n"
        const val MIN_BUDGET_MINOR = 100L
    }
}
