package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.usecase.MealPlanTitles
import dev.andre.nutritionist.domain.model.copyForClient
import dev.andre.nutritionist.domain.model.isCoachingPlanOf
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.GrantSource
import dev.andre.nutritionist.domain.model.GrantTargetType
import dev.andre.nutritionist.domain.model.MealPlanSearchCriteria
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.repository.CardMarkKind
import dev.andre.nutritionist.domain.repository.CardMarkRepository
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RecipeSearchCriteria
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.repository.MealPlanRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeRepository
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import dev.andre.nutritionist.domain.usecase.ApplyMealPlanDayToDiaryUseCase
import dev.andre.nutritionist.domain.usecase.LogRecipeToDiaryUseCase
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import dev.andre.nutritionist.domain.usecase.PlaceFoodInMealPlansUseCase
import dev.andre.nutritionist.domain.usecase.PlannedFood
import dev.andre.nutritionist.domain.usecase.PlannedFoodSource
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import dev.andre.nutritionist.domain.model.scheduleFrom
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import dev.andre.nutritionist.domain.model.copyFor
import dev.andre.nutritionist.domain.model.isFreeToCopy

@OptIn(ExperimentalUuidApi::class)
class MealPlansCommandsFlowHandler(
    private val mealPlanRepository: MealPlanRepository,
    private val recipeCatalogRepository: RecipeCatalogRepository,
    private val coachingRepository: CoachingRepository,
    private val logRecipeToDiaryUseCase: LogRecipeToDiaryUseCase,
    private val applyMealPlanDayToDiaryUseCase: ApplyMealPlanDayToDiaryUseCase,
    private val dispatchers: CoroutineDispatchers,
    private val profileRepository: ProfileRepository? = null,
    private val catalogRepository: CatalogRepository? = null,
    private val recipeRepository: RecipeRepository? = null,
    private val settingsRepository: AppSettingsRepository? = null,
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val cardMarks: CardMarkRepository? = null,
) : CommandsFlowHandler<MealPlansCommand, MealPlansEvent> {

    private val extrasLoader = MealPlanItemExtrasLoader(recipeCatalogRepository, catalogRepository)
    private val favoriteToggler = MealPlanFavoriteToggler(recipeCatalogRepository, recipeRepository, catalogRepository)
    private val placeFood = PlaceFoodInMealPlansUseCase(mealPlanRepository)

    /**
     * Сначала показывается сохранённое на устройстве, затем ответ сервера. Без связи, при отказе и при
     * молчащем сервере остаётся сохранённое: пустой список с возможностью создать план, а не ошибка.
     */
    private fun load(command: MealPlansCommand.LoadAll): Flow<MealPlansEvent> = flow<MealPlansEvent> {
        val saved = withContext(dispatchers.io) { readSaved(command) }
        if (saved.plans.isNotEmpty()) emit(MealPlansEvent.Internal.DataLoaded(saved))
        val fresh = withTimeoutOrNull(SERVER_WAIT_MS) { withContext(dispatchers.io) { readFresh(command, saved) } }
        val offline = saved.copy(
            isFromCache = true,
            isInitialPlanMissing = command.initialPlanId != null && saved.initialPlan == null,
        )
        emit(MealPlansEvent.Internal.DataLoaded(fresh ?: offline))
    }.catch { error ->
        if (error is CancellationException) throw error
        emit(MealPlansEvent.Internal.LoadFailed(error))
    }

    /** В разделе «Клиенты» — планы для клиентов, иначе свои личные и общедоступные. */
    private fun MealPlanTemplate.isListed(command: MealPlansCommand.LoadAll) = when {
        command.clientPlansOnly -> isCoachingPlanOf(command.userId)
        authorId == command.userId -> !isCoachingPlanOf(command.userId)
        else -> visibility == ContentVisibility.PUBLIC
    }

    private suspend fun readSaved(command: MealPlansCommand.LoadAll): MealPlansSnapshot {
        val cached = mealPlanRepository.getCachedMealPlans().getOrThrow()
        val query = command.query.trim()
        val plans = cached.filter { it.isListed(command) && (query.isEmpty() || it.title.contains(query, ignoreCase = true)) }
        val favoriteRecipes = recipeRepository?.observeSavedRecipes()?.firstOrNull().orEmpty()
        val myRecipes = recipeCatalogRepository.observeMyRecipes().firstOrNull().orEmpty()
        val profile = profileRepository?.observeProfile(command.userId)?.firstOrNull()
        val favoriteProducts = catalogRepository?.observeFavoriteProducts()?.firstOrNull().orEmpty()
        return MealPlansSnapshot(
            plans = plans,
            recipes = (myRecipes + favoriteRecipes).distinctBy { it.id },
            initialPlan = command.initialPlanId?.let { id -> cached.firstOrNull { it.id == id } },
            activePlanIds = settingsRepository?.settings?.value?.shownMealPlanIds.orEmpty(),
            targets = PlanTargets(
                calories = profile?.nutritionGoal?.targetCalories?.takeIf { it > 0 } ?: PlanTargets.DEFAULT_CALORIES,
                dailyBudget = profile?.weeklyBudget?.takeIf { it > 0.0 }?.let { Money.fromRubles(it / DAYS_IN_WEEK) },
            ),
            favoriteIds = (favoriteRecipes.map { it.id.raw } + favoriteProducts.map { it.id.raw }).toSet(),
        )
    }

    /** null — сервер не дал список планов, и показывать нужно сохранённое. */
    private suspend fun readFresh(command: MealPlansCommand.LoadAll, saved: MealPlansSnapshot): MealPlansSnapshot? =
        coroutineScope {
            val plansDeferred = async {
                if (command.clientPlansOnly) {
                    placeFood.ownedPlans(command.userId, command.query)
                } else {
                    mealPlanRepository.searchMealPlans(
                        MealPlanSearchCriteria(query = command.query, pageSize = 30),
                    ).map { it.items }
                }
            }
            val recipesDeferred = async {
                recipeCatalogRepository.searchPublicRecipes(RecipeSearchCriteria(query = command.query, pageSize = 30))
            }
            val selectedDeferred = command.initialPlanId?.let { id -> async { mealPlanRepository.getMealPlanById(id) } }
            val plansResult = plansDeferred.await()
            val plans = plansResult.getOrElse { error ->
                if (error is CancellationException) throw error
                recipesDeferred.cancel()
                selectedDeferred?.cancel()
                return@coroutineScope null
            }
            val publicRecipes = recipesDeferred.await().getOrNull()?.items.orEmpty()
            val selected = selectedDeferred?.await()?.getOrNull() ?: saved.initialPlan
            saved.copy(
                plans = plans,
                recipes = (publicRecipes + saved.recipes).distinctBy { it.id },
                initialPlan = selected,
                isInitialPlanMissing = command.initialPlanId != null && selected == null &&
                    plans.none { it.id == command.initialPlanId },
            )
        }

    private suspend fun copyPlan(command: MealPlansCommand.CopyPlan): MealPlansEvent {
        // В результатах поиска план может быть без блюд, поэтому он читается целиком.
        val source = mealPlanRepository.getMealPlanById(command.planId).getOrElse { error ->
            if (error is CancellationException) throw error
            return MealPlansEvent.Internal.ActionFailed(error)
        }
        if (!source.isFreeToCopy) {
            return MealPlansEvent.Internal.ActionFailed(IllegalStateException("Этот план нельзя добавить себе"))
        }
        val ownerType = if (command.isCoach) RecipeAuthorType.COACH else RecipeAuthorType.USER
        val saved = mealPlanRepository.saveMealPlan(source.copyFor(command.userId, ownerType)).getOrElse { error ->
            if (error is CancellationException) throw error
            return MealPlansEvent.Internal.ActionFailed(error)
        }
        cardMarks?.mark(CardLink.OfPlan(source.id), CardMarkKind.COPY, active = true)
        return MealPlansEvent.Internal.PlanSaved(plan = saved, message = "Добавлено в мои планы")
    }

    /** null — цены не успели прийти: прежние остаются на экране, новые покажутся при открытии плана. */
    private suspend fun extrasSoon(plan: MealPlanTemplate, regionId: RegionId?): MealPlansEvent? =
        withTimeoutOrNull(EXTRAS_WAIT_MS) { extrasLoader.load(plan, regionId) }
            ?.let { MealPlansEvent.Internal.ExtrasLoaded(it) }

    private suspend fun copyToClient(command: MealPlansCommand.CopyToClient): MealPlansEvent {
        // Сохранённая копия с блюдами берётся сразу, без ожидания сервера.
        val saved = mealPlanRepository.getCachedMealPlans().getOrNull().orEmpty()
            .firstOrNull { plan -> plan.id == command.planId && plan.days.any { it.items.isNotEmpty() } }
        val source = saved ?: mealPlanRepository.getMealPlanById(command.planId).getOrElse { error ->
            if (error is CancellationException) throw error
            return MealPlansEvent.Internal.ActionFailed(error)
        }
        val copy = mealPlanRepository.saveMealPlan(source.copyForClient(command.clientId)).getOrElse { error ->
            if (error is CancellationException) throw error
            return MealPlansEvent.Internal.ActionFailed(error)
        }
        return MealPlansEvent.Internal.PlanSaved(plan = copy, message = "План добавлен клиенту")
    }

    private suspend fun applyToDates(command: MealPlansCommand.ApplyPlanToDates): MealPlansEvent {
        val schedule = command.plan.scheduleFrom(command.dates)
        if (schedule.isEmpty()) return MealPlansEvent.Internal.ActionFailed(IllegalStateException("В плане нет блюд"))
        // mutable by design: running total of the records added to the diary.
        var added = 0
        for ((date, day) in schedule) {
            // Полдень выбранной даты: запись не уедет в соседний день при смене часового пояса.
            val noon = date.atTime(LocalTime(hour = 12, minute = 0)).toInstant(timeZone())
            val records = applyMealPlanDayToDiaryUseCase(day = day, recordedAt = noon).getOrElse { error ->
                if (error is CancellationException) throw error
                return MealPlansEvent.Internal.ActionFailed(error)
            }
            added += records.size
        }
        val days = schedule.map { it.first }.distinct().size
        return MealPlansEvent.Internal.ActionSucceeded("В дневник добавлено блюд: $added, дней: $days")
    }

    override fun handle(commands: Flow<MealPlansCommand>): Flow<MealPlansEvent> = flow {
        // mutable by design: region of the current user, refreshed on every full load.
        var regionId: RegionId? = null
        commands.collect { command ->
            when (command) {
                is MealPlansCommand.LoadAll -> {
                    // Регион нужен ценам блюд и берётся из профиля на устройстве.
                    regionId = withContext(dispatchers.io) {
                        profileRepository?.observeProfile(command.userId)?.firstOrNull()?.regionId
                    }
                    emitAll(load(command))
                }

                is MealPlansCommand.CreatePlan -> {
                    val known = withContext(dispatchers.io) { mealPlanRepository.getCachedMealPlans().getOrDefault(emptyList()) }
                    if (MealPlanTitles.isTaken(command.title, command.authorId, known)) {
                        emit(
                            MealPlansEvent.Internal.ActionFailed(
                                DomainError.ValidationError("title", MealPlanTitles.TAKEN_MESSAGE),
                            ),
                        )
                    } else {
                        val planId = MealPlanTemplateId(Uuid.random().toString())
                        // Новый план пустой: блюда пользователь добавляет сам.
                        val plan = MealPlanTemplate(
                            id = planId,
                            authorId = command.authorId,
                            authorType = if (command.isCoach) RecipeAuthorType.COACH else RecipeAuthorType.USER,
                            title = command.title,
                            description = command.description.ifBlank { null },
                            durationDays = command.durationDays,
                            visibility = command.visibility,
                            accessMode = command.accessMode,
                            price = Money.fromMinor(command.priceMinor),
                            days = emptyList(),
                            clientId = command.clientId,
                            kind = command.kind,
                        )
                        val result = withContext(dispatchers.io) {
                            mealPlanRepository.saveMealPlan(plan)
                        }
                        result.fold(
                            onSuccess = { saved ->
                                emit(
                                    MealPlansEvent.Internal.PlanSaved(
                                        plan = saved,
                                        message = "Меню сохранено (${saved.title})",
                                        extras = extrasLoader.load(saved, regionId),
                                    ),
                                )
                            },
                            onFailure = { error ->
                                if (error is CancellationException) throw error
                                emit(MealPlansEvent.Internal.ActionFailed(error))
                            },
                        )
                    }
                }

                is MealPlansCommand.UpdatePlan -> {
                    val result = withContext(dispatchers.io) { mealPlanRepository.updateMealPlan(command.plan) }
                    result.fold(
                        onSuccess = { saved ->
                            // Правка уже на устройстве: подтверждение не ждёт цен из сети.
                            emit(MealPlansEvent.Internal.PlanSaved(plan = saved, message = command.message))
                            extrasSoon(saved, regionId)?.let { emit(it) }
                        },
                        onFailure = { error ->
                            if (error is CancellationException) throw error
                            emit(MealPlansEvent.Internal.ActionFailed(error))
                            // Экран уже показал правку, поэтому возвращаем сохранённую версию плана.
                            loadDetails(command.plan.id, regionId)?.let { emit(it) }
                        },
                    )
                }

                is MealPlansCommand.LoadPlanDetails -> {
                    val result = withContext(dispatchers.io) { mealPlanRepository.getMealPlanById(command.planId) }
                    result.fold(
                        onSuccess = { plan ->
                            emit(MealPlansEvent.Internal.PlanDetailsLoaded(plan, extrasLoader.load(plan, regionId)))
                        },
                        onFailure = { error ->
                            if (error is CancellationException) throw error
                            emit(MealPlansEvent.Internal.ActionFailed(error))
                        },
                    )
                }

                is MealPlansCommand.AddDish -> {
                    val recipe = command.recipe
                    val weight = recipe.portionWeight()
                    val placed = withContext(dispatchers.io) {
                        // Список может не содержать ингредиентов, поэтому цену берём из полной карточки.
                        val detailed = recipeCatalogRepository.getRecipeById(recipe.id).getOrElse { error ->
                            if (error is CancellationException) throw error
                            recipe
                        }
                        placeFood(
                            userId = command.userId,
                            food = PlannedFood(
                                source = PlannedFoodSource.Recipe(recipe.id),
                                name = recipe.title,
                                grams = weight,
                                nutrition = recipe.nutrition * (weight / 100.0),
                                cost = detailed.estimatedCost.takeIf { it.amountMinor > 0L }
                                    ?.let { it / detailed.servingsCount.coerceAtLeast(1).toLong() },
                            ),
                            placement = MealPlanPlacement(setOf(command.planId), command.slot, command.dayNumber),
                        )
                    }
                    placed.fold(
                        onSuccess = {
                            val message = "Добавлено в план: ${recipe.title}"
                            val plan = withContext(dispatchers.io) {
                                mealPlanRepository.getMealPlanById(command.planId)
                            }.getOrElse { error ->
                                if (error is CancellationException) throw error
                                null
                            }
                            if (plan != null) {
                                emit(MealPlansEvent.Internal.PlanSaved(plan = plan, message = message))
                                extrasSoon(plan, regionId)?.let { emit(it) }
                            } else {
                                emit(MealPlansEvent.Internal.ActionSucceeded(message))
                            }
                        },
                        onFailure = { error ->
                            if (error is CancellationException) throw error
                            emit(MealPlansEvent.Internal.ActionFailed(error))
                        },
                    )
                }

                is MealPlansCommand.DeletePlan -> {
                    val result = withContext(dispatchers.io) { mealPlanRepository.deleteMealPlan(command.planId) }
                    result.fold(
                        onSuccess = { emit(MealPlansEvent.Internal.PlanDeleted(command.planId)) },
                        onFailure = { error ->
                            if (error is CancellationException) throw error
                            emit(MealPlansEvent.Internal.ActionFailed(error))
                        },
                    )
                }

                is MealPlansCommand.SetPlanShown -> {
                    val settings = settingsRepository
                    if (settings != null) {
                        settings.update {
                            val others = it.shownMealPlanIds - command.planId
                            it.copy(shownMealPlanIds = if (command.isShown) others + command.planId else others)
                        }
                        emit(MealPlansEvent.Internal.PlanShownChanged(command.planId, command.isShown))
                    }
                }

                is MealPlansCommand.ToggleFavorite -> {
                    val result = withContext(dispatchers.io) { favoriteToggler.toggle(command.item) }
                    result.fold(
                        onSuccess = { emit(MealPlansEvent.Internal.FavoriteChanged(command.item.itemId, it)) },
                        onFailure = { error ->
                            if (error is CancellationException) throw error
                            emit(MealPlansEvent.Internal.ActionFailed(error))
                        },
                    )
                }

                is MealPlansCommand.SubscribeToPlan -> {
                    val result = withContext(dispatchers.io) {
                        coachingRepository.grantAccess(
                            userId = command.userId,
                            targetType = GrantTargetType.MEAL_PLAN,
                            targetId = command.planId.raw,
                            grantSource = GrantSource.SUBSCRIPTION,
                        )
                    }
                    result.fold(
                        onSuccess = {
                            emit(MealPlansEvent.Internal.ActionSucceeded("Подписка на меню оформлена"))
                        },
                        onFailure = { error ->
                            if (error is CancellationException) throw error
                            emit(MealPlansEvent.Internal.ActionFailed(error))
                        },
                    )
                }

                is MealPlansCommand.ApplyPlanToDates -> emit(applyToDates(command))

                is MealPlansCommand.CopyPlan -> emit(withContext(dispatchers.io) { copyPlan(command) })

                is MealPlansCommand.CopyToClient -> emit(withContext(dispatchers.io) { copyToClient(command) })

                is MealPlansCommand.PublishRecipe -> {
                    val result = withContext(dispatchers.io) {
                        recipeCatalogRepository.publishRecipe(command.recipeId, ContentVisibility.PUBLIC)
                    }
                    result.fold(
                        onSuccess = { recipe ->
                            emit(MealPlansEvent.Internal.RecipeUpdated(recipe, "Рецепт опубликован (PUBLIC)"))
                        },
                        onFailure = { error ->
                            if (error is CancellationException) throw error
                            emit(MealPlansEvent.Internal.ActionFailed(error))
                        },
                    )
                }

                is MealPlansCommand.ForkRecipe -> {
                    val result = withContext(dispatchers.io) {
                        recipeCatalogRepository.forkRecipe(originId = command.recipeId)
                    }
                    result.fold(
                        onSuccess = { recipe ->
                            emit(MealPlansEvent.Internal.RecipeUpdated(recipe, "Скопировано к себе: ${recipe.title}"))
                        },
                        onFailure = { error ->
                            if (error is CancellationException) throw error
                            emit(MealPlansEvent.Internal.ActionFailed(error))
                        },
                    )
                }

                is MealPlansCommand.LogRecipeToDiary -> {
                    val result = logRecipeToDiaryUseCase(
                        recipe = command.recipe,
                        weightGrams = command.recipe.portionWeight(),
                    )
                    result.fold(
                        onSuccess = { record ->
                            emit(
                                MealPlansEvent.Internal.ActionSucceeded(
                                    "Записано в дневник: ${record.nameSnapshot}",
                                ),
                            )
                        },
                        onFailure = { error ->
                            if (error is CancellationException) throw error
                            emit(MealPlansEvent.Internal.ActionFailed(error))
                        },
                    )
                }

                is MealPlansCommand.CreateQuickRecipe -> {
                    val recipe = Recipe(
                        id = RecipeId(Uuid.random().toString()),
                        title = "Белковый боул с киноа",
                        authorType = if (command.isCoach) RecipeAuthorType.COACH else RecipeAuthorType.USER,
                        authorId = command.authorId,
                        description = "Быстрый сбалансированный приём пищи",
                        visibility = ContentVisibility.PRIVATE,
                        servingsCount = 1,
                        totalWeightGrams = 300.0,
                        nutrition = NutritionFacts(calories = 160.0, proteins = 14.0, fats = 5.0, carbs = 16.0),
                        mealType = MealType.LUNCH,
                        estimatedCost = Money.fromMinor(24_000L),
                        cookingTimeMinutes = 15,
                    )
                    val result = withContext(dispatchers.io) {
                        recipeCatalogRepository.saveRecipe(recipe)
                    }
                    result.fold(
                        onSuccess = { saved ->
                            emit(MealPlansEvent.Internal.RecipeUpdated(saved, "Создан рецепт: ${saved.title}"))
                        },
                        onFailure = { error ->
                            if (error is CancellationException) throw error
                            emit(MealPlansEvent.Internal.ActionFailed(error))
                        },
                    )
                }
            }
        }
    }

    private suspend fun loadDetails(
        planId: MealPlanTemplateId,
        regionId: RegionId?,
    ): MealPlansEvent.Internal.PlanDetailsLoaded? {
        val plan = withContext(dispatchers.io) { mealPlanRepository.getMealPlanById(planId) }.getOrElse { error ->
            if (error is CancellationException) throw error
            return null
        }
        return MealPlansEvent.Internal.PlanDetailsLoaded(plan, extrasLoader.load(plan, regionId))
    }

    private fun Recipe.portionWeight(): Double {
        val weight = totalWeightGrams.takeIf { it > 0.0 }
            ?: ingredients.sumOf { it.weightGrams }.takeIf { it > 0.0 }
            ?: DEFAULT_RECIPE_WEIGHT_GRAMS
        return weight / servingsCount.coerceAtLeast(1)
    }

    private companion object {
        const val EXTRAS_WAIT_MS = 3_000L
        const val DAYS_IN_WEEK = 7.0
        const val SERVER_WAIT_MS = 6_000L
        const val DEFAULT_RECIPE_WEIGHT_GRAMS = 200.0
    }
}
