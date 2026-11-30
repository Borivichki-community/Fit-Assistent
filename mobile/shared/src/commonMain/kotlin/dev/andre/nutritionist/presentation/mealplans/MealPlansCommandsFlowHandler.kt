package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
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
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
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

    private data class LoadedPlans(val result: Result<List<MealPlanTemplate>>, val isFromCache: Boolean = false)

    /** Без сети отдаёт сохранённые планы: свои, а вне кабинета тренера — ещё и общедоступные. */
    private suspend fun loadPlans(command: MealPlansCommand.LoadAll): LoadedPlans {
        val remote = if (command.clientPlansOnly) {
            placeFood.ownedPlans(command.userId, command.query)
        } else {
            mealPlanRepository.searchMealPlans(
                MealPlanSearchCriteria(query = command.query, pageSize = 30),
            ).map { it.items }
        }
        if (remote.exceptionOrNull() !is DomainError.NetworkUnavailable) return LoadedPlans(remote)
        val cached = mealPlanRepository.getCachedMealPlans(command.query).getOrNull().orEmpty().filter {
            it.authorId == command.userId ||
                !command.clientPlansOnly && it.visibility == ContentVisibility.PUBLIC
        }
        return if (cached.isEmpty()) LoadedPlans(remote) else LoadedPlans(Result.success(cached), isFromCache = true)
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
                    val event = try {
                        coroutineScope {
                            val plansDeferred = async(dispatchers.io) { loadPlans(command) }
                            val publicRecipesDeferred = async(dispatchers.io) {
                                recipeCatalogRepository.searchPublicRecipes(
                                    RecipeSearchCriteria(query = command.query, pageSize = 30),
                                )
                            }
                            val localRecipesDeferred = async(dispatchers.io) {
                                recipeCatalogRepository.observeMyRecipes().firstOrNull().orEmpty()
                            }
                            val selectedDeferred = command.initialPlanId?.let { id ->
                                async(dispatchers.io) { mealPlanRepository.getMealPlanById(id) }
                            }

                            val loadedPlans = plansDeferred.await()
                            val plansResult = loadedPlans.result
                            val recipesResult = publicRecipesDeferred.await()
                            val localRecipes = localRecipesDeferred.await()
                            val selectedPlan = selectedDeferred?.await()?.getOrNull()
                            val profile = withContext(dispatchers.io) {
                                profileRepository?.observeProfile(command.userId)?.firstOrNull()
                            }
                            regionId = profile?.regionId
                            val favorites = withContext(dispatchers.io) {
                                val recipes = recipeRepository?.observeSavedRecipes()?.firstOrNull().orEmpty()
                                val products = catalogRepository?.observeFavoriteProducts()?.firstOrNull().orEmpty()
                                (recipes.map { it.id.raw } + products.map { it.id.raw }).toSet()
                            }

                            if (plansResult.isFailure && (command.clientPlansOnly || recipesResult.isFailure && localRecipes.isEmpty())) {
                                val err = plansResult.exceptionOrNull()
                                    ?: recipesResult.exceptionOrNull()
                                    ?: IllegalStateException("Ошибка загрузки планов")
                                if (err is CancellationException) throw err
                                MealPlansEvent.Internal.LoadFailed(err)
                            } else {
                                val mergedRecipes = (recipesResult.getOrNull()?.items.orEmpty() + localRecipes)
                                    .distinctBy { it.id }
                                MealPlansEvent.Internal.DataLoaded(
                                    MealPlansSnapshot(
                                        plans = plansResult.getOrNull().orEmpty(),
                                        recipes = mergedRecipes,
                                        initialPlan = selectedPlan,
                                        activePlanIds = settingsRepository?.settings?.value?.shownMealPlanIds.orEmpty(),
                                        targets = PlanTargets(
                                            calories = profile?.nutritionGoal?.targetCalories
                                                ?.takeIf { it > 0 } ?: PlanTargets.DEFAULT_CALORIES,
                                            dailyBudget = profile?.weeklyBudget?.takeIf { it > 0.0 }
                                                ?.let { Money.fromRubles(it / DAYS_IN_WEEK) },
                                        ),
                                        favoriteIds = favorites,
                                        isFromCache = loadedPlans.isFromCache,
                                        isInitialPlanMissing = command.initialPlanId != null && selectedPlan == null &&
                                            plansResult.getOrNull().orEmpty().none { it.id == command.initialPlanId },
                                    ),
                                )
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        MealPlansEvent.Internal.LoadFailed(error)
                    }
                    emit(event)
                }

                is MealPlansCommand.CreatePlan -> {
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

                is MealPlansCommand.UpdatePlan -> {
                    val result = withContext(dispatchers.io) { mealPlanRepository.updateMealPlan(command.plan) }
                    result.fold(
                        onSuccess = { saved ->
                            emit(
                                MealPlansEvent.Internal.PlanSaved(
                                    plan = saved,
                                    message = command.message,
                                    extras = extrasLoader.load(saved, regionId),
                                ),
                            )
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
                            val details = loadDetails(command.planId, regionId)
                            if (details != null) {
                                emit(
                                    MealPlansEvent.Internal.PlanSaved(
                                        plan = details.plan,
                                        message = "Добавлено в план: ${recipe.title}",
                                        extras = details.extras,
                                    ),
                                )
                            } else {
                                emit(MealPlansEvent.Internal.ActionSucceeded("Добавлено в план: ${recipe.title}"))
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
        const val DAYS_IN_WEEK = 7.0
        const val DEFAULT_RECIPE_WEIGHT_GRAMS = 200.0
    }
}
