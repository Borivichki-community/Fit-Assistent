package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.GrantSource
import dev.andre.nutritionist.domain.model.GrantTargetType
import dev.andre.nutritionist.domain.model.MealPlanDay
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.domain.model.MealPlanSearchCriteria
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PlanItemType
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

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
) : CommandsFlowHandler<MealPlansCommand, MealPlansEvent> {

    private val extrasLoader = MealPlanItemExtrasLoader(recipeCatalogRepository, catalogRepository)
    private val favoriteToggler = MealPlanFavoriteToggler(recipeCatalogRepository, recipeRepository, catalogRepository)
    private val placeFood = PlaceFoodInMealPlansUseCase(mealPlanRepository)

    override fun handle(commands: Flow<MealPlansCommand>): Flow<MealPlansEvent> = flow {
        // mutable by design: region of the current user, refreshed on every full load.
        var regionId: RegionId? = null
        commands.collect { command ->
            when (command) {
                is MealPlansCommand.LoadAll -> {
                    val event = try {
                        coroutineScope {
                            val plansDeferred = async(dispatchers.io) {
                                if (command.clientPlansOnly) {
                                    placeFood.ownedPlans(command.userId, command.query)
                                } else {
                                    mealPlanRepository.searchMealPlans(
                                        MealPlanSearchCriteria(query = command.query, pageSize = 30),
                                    ).map { it.items }
                                }
                            }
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

                            val plansResult = plansDeferred.await()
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
                                        activePlanId = settingsRepository?.settings?.value?.activeMealPlanId,
                                        targets = PlanTargets(
                                            calories = profile?.nutritionGoal?.targetCalories
                                                ?.takeIf { it > 0 } ?: PlanTargets.DEFAULT_CALORIES,
                                            dailyBudget = profile?.weeklyBudget?.takeIf { it > 0.0 }
                                                ?.let { Money.fromRubles(it / DAYS_IN_WEEK) },
                                        ),
                                        favoriteIds = favorites,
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
                    val dayItems = buildStarterDays(planId, command.durationDays, command.starterRecipe)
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
                        days = dayItems,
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

                is MealPlansCommand.SetActivePlan -> {
                    val settings = settingsRepository
                    if (settings != null) {
                        settings.update { it.copy(activeMealPlanId = command.planId) }
                        emit(MealPlansEvent.Internal.ActivePlanChanged(command.planId))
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

                is MealPlansCommand.ApplyPlanDay -> {
                    val result = applyMealPlanDayToDiaryUseCase(
                        plan = command.plan,
                        dayNumber = command.dayNumber,
                    )
                    result.fold(
                        onSuccess = { records ->
                            emit(
                                MealPlansEvent.Internal.ActionSucceeded(
                                    "В дневник добавлено блюд: ${records.size}",
                                ),
                            )
                        },
                        onFailure = { error ->
                            if (error is CancellationException) throw error
                            emit(MealPlansEvent.Internal.ActionFailed(error))
                        },
                    )
                }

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

    private fun buildStarterDays(
        planId: MealPlanTemplateId,
        durationDays: Int,
        starterRecipe: Recipe?,
    ): List<MealPlanDay> {
        val recipe = starterRecipe ?: return emptyList()
        val weight = recipe.totalWeightGrams.takeIf { it > 0.0 } ?: 250.0
        val portionNutrition = recipe.nutrition * (weight / 100.0)
        return (1..durationDays).map { day ->
            MealPlanDay(
                dayNumber = day,
                items = listOf(
                    MealPlanItem(
                        id = MealPlanItemId(Uuid.random().toString()),
                        planId = planId,
                        dayNumber = day,
                        mealSlot = recipe.mealType,
                        itemType = PlanItemType.RECIPE,
                        itemId = recipe.id.raw,
                        nameSnapshot = recipe.title,
                        weightGrams = weight,
                        nutrition = portionNutrition,
                        estimatedCost = recipe.estimatedCost,
                    ),
                ),
                totalNutrition = portionNutrition,
                estimatedCost = recipe.estimatedCost,
            )
        }
    }

    private companion object {
        const val DAYS_IN_WEEK = 7.0
        const val DEFAULT_RECIPE_WEIGHT_GRAMS = 200.0
    }
}
