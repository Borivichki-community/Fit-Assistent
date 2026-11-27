package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.calculator.RecipeNutritionCalculator
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RecipeIngredient
import dev.andre.nutritionist.domain.model.RecipeIngredientId
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter
import kotlin.math.roundToLong
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

class RecipeDetailUpdate :
    DslUpdate<RecipeDetailState, RecipeDetailEvent, RecipeDetailCommand, RecipeDetailNews>() {

    @OptIn(ExperimentalUuidApi::class)
    override fun NextBuilder<RecipeDetailState, RecipeDetailCommand, RecipeDetailNews>.update(
        event: RecipeDetailEvent,
    ) {
        when (event) {
            is RecipeDetailEvent.Ui.Init -> {
                val initialPortion = event.initialWeightGrams?.takeIf { it > 0.0 } ?: 100.0
                if (event.recipeId == null && event.mealRecordId == null) {
                    state {
                        RecipeDetailState(
                            recipeId = null,
                            isEditable = true,
                            mealRecordId = null,
                            targetMealType = event.mealType ?: MealType.LUNCH,
                            dateEpochMs = event.dateEpochMs,
                            portionGrams = initialPortion,
                            caloriesPer100gInput = "0",
                            proteinsPer100gInput = "0",
                            fatsPer100gInput = "0",
                            carbsPer100gInput = "0",
                            content = RecipeDetailState.Content.Ready(),
                        )
                    }
                    commands(RecipeDetailCommand.Load(recipeId = null, mealRecordId = null))
                } else {
                    state {
                        RecipeDetailState(
                            recipeId = event.recipeId,
                            isEditable = event.isEditable,
                            mealRecordId = event.mealRecordId,
                            targetMealType = event.mealType ?: MealType.LUNCH,
                            dateEpochMs = event.dateEpochMs,
                            portionGrams = initialPortion,
                            content = RecipeDetailState.Content.Loading,
                        )
                    }
                    commands(RecipeDetailCommand.Load(recipeId = event.recipeId, mealRecordId = event.mealRecordId))
                }
            }

            is RecipeDetailEvent.Ui.TitleChanged -> ifEditable { copy(title = event.value) }
            is RecipeDetailEvent.Ui.DescriptionChanged -> ifEditable { copy(description = event.value) }
            is RecipeDetailEvent.Ui.InstructionsChanged -> ifEditable { copy(instructions = event.value) }
            is RecipeDetailEvent.Ui.MealTypeSelected -> state { copy(targetMealType = event.mealType) }
            is RecipeDetailEvent.Ui.CookingTimeChanged -> ifEditable { copy(cookingTimeMinutes = event.minutes.coerceAtLeast(0)) }

            is RecipeDetailEvent.Ui.ServingsDelta -> ifEditable {
                copy(servingsCount = (servingsCount + event.delta).coerceIn(1, 20))
            }

            is RecipeDetailEvent.Ui.PortionDelta -> {
                state { copy(portionGrams = (portionGrams + event.deltaGrams).coerceIn(10.0, 2000.0)) }
            }

            is RecipeDetailEvent.Ui.CaloriesChanged -> ifEditable {
                copy(manualNutritionOverride = true, caloriesPer100gInput = event.value)
            }

            is RecipeDetailEvent.Ui.ProteinsChanged -> ifEditable {
                copy(manualNutritionOverride = true, proteinsPer100gInput = event.value)
            }

            is RecipeDetailEvent.Ui.FatsChanged -> ifEditable {
                copy(manualNutritionOverride = true, fatsPer100gInput = event.value)
            }

            is RecipeDetailEvent.Ui.CarbsChanged -> ifEditable {
                copy(manualNutritionOverride = true, carbsPer100gInput = event.value)
            }

            RecipeDetailEvent.Ui.ResetManualNutritionClicked -> ifEditable {
                val recalculated = RecipeNutritionCalculator.calculateSummary(ingredients).nutritionPer100g
                copy(
                    manualNutritionOverride = false,
                    caloriesPer100gInput = NutritionFormatter.formatMacroValue(recalculated.calories),
                    proteinsPer100gInput = NutritionFormatter.formatMacroValue(recalculated.proteins),
                    fatsPer100gInput = NutritionFormatter.formatMacroValue(recalculated.fats),
                    carbsPer100gInput = NutritionFormatter.formatMacroValue(recalculated.carbs),
                )
            }

            is RecipeDetailEvent.Ui.IngredientAdded -> {
                if (!state.isEditable) return
                val product = event.product
                val weight = event.weightGrams.coerceAtLeast(1.0)
                val unitPrice = product.prices.firstOrNull()?.price?.amount
                val updatedPrices = if (unitPrice != null) {
                    state.ingredientUnitPrices + (product.id to unitPrice)
                } else {
                    state.ingredientUnitPrices
                }
                val newIng = RecipeIngredient(
                    id = RecipeIngredientId(Uuid.random().toString()),
                    productId = product.id,
                    name = product.name,
                    weightGrams = weight,
                    nutritionPer100g = product.nutritionPer100g,
                    cost = unitPrice?.let {
                        Money.fromMinor((it.amountMinor * (weight / 100.0)).roundToLong())
                    },
                )
                val nextList = state.ingredients + newIng
                applyIngredientsUpdate(nextList, updatedPrices)
                if (unitPrice == null && product.id.raw.isNotBlank()) {
                    commands(RecipeDetailCommand.ResolveIngredientPrice(product.id))
                }
            }

            is RecipeDetailEvent.Ui.IngredientWeightChanged -> {
                if (!state.isEditable) return
                val newWeight = event.weightGrams.coerceIn(1.0, 5000.0)
                val nextList = state.ingredients.map { ing ->
                    if (ing.id == event.ingredientId) {
                        val unitPrice = ing.productId?.let { state.ingredientUnitPrices[it] }
                        val cost = unitPrice?.let {
                            Money.fromMinor((it.amountMinor * (newWeight / 100.0)).roundToLong())
                        }
                        ing.copy(weightGrams = newWeight, cost = cost)
                    } else {
                        ing
                    }
                }
                applyIngredientsUpdate(nextList, state.ingredientUnitPrices)
            }

            is RecipeDetailEvent.Ui.IngredientRemoved -> {
                if (!state.isEditable) return
                val nextList = state.ingredients.filterNot { it.id == event.ingredientId }
                applyIngredientsUpdate(nextList, state.ingredientUnitPrices)
            }

            RecipeDetailEvent.Ui.AddIngredientClicked -> {
                if (!state.isEditable) return
                news(RecipeDetailNews.NavigateToPickIngredient)
            }

            RecipeDetailEvent.Ui.ToggleFavorite -> {
                val draft = buildDraftRecipe(state)
                state { copy(isFavorite = !isFavorite) }
                commands(RecipeDetailCommand.ToggleFavorite(draft))
            }

            RecipeDetailEvent.Ui.AddToDiaryClicked -> {
                val ready = state.content as? RecipeDetailState.Content.Ready ?: return
                if (ready.isLoggingToDiary || state.title.isBlank()) return
                val draft = buildDraftRecipe(state)
                state { copy(content = ready.copy(isLoggingToDiary = true)) }
                commands(
                    RecipeDetailCommand.AddToDiary(
                        recipe = draft,
                        portionGrams = state.portionGrams,
                        mealType = state.targetMealType,
                        dateEpochMs = state.dateEpochMs,
                    ),
                )
            }

            RecipeDetailEvent.Ui.ForkToMineClicked -> {
                val ready = state.content as? RecipeDetailState.Content.Ready ?: return
                val originId = state.recipeId ?: return
                if (ready.isSaving) return
                state { copy(content = ready.copy(isSaving = true)) }
                commands(RecipeDetailCommand.ForkToMine(originId = originId, newTitle = state.title.takeIf { it.isNotBlank() }))
            }

            RecipeDetailEvent.Ui.SaveClicked -> {
                val ready = state.content as? RecipeDetailState.Content.Ready ?: return
                if (!state.isEditable || ready.isSaving) return
                if (state.title.isBlank()) {
                    news(RecipeDetailNews.ShowSnackbar("Введите название рецепта"))
                    return
                }
                val draft = buildDraftRecipe(state)
                state { copy(content = ready.copy(isSaving = true)) }
                commands(
                    RecipeDetailCommand.Save(
                        isCreateMode = state.recipeId == null,
                        isOwnedByUser = state.isOwnedByCurrentUser,
                        recipe = draft,
                        portionGrams = state.portionGrams,
                        mealType = state.targetMealType,
                        originalMealRecord = state.originalMealRecord,
                        isFavorite = state.isFavorite,
                    ),
                )
            }

            RecipeDetailEvent.Ui.PublishClicked -> {
                val ready = state.content as? RecipeDetailState.Content.Ready ?: return
                if (!state.isEditable || ready.isPublishing) return
                if (state.title.isBlank()) {
                    news(RecipeDetailNews.ShowSnackbar("Введите название рецепта перед публикацией"))
                    return
                }
                val draft = buildDraftRecipe(state)
                state { copy(content = ready.copy(isPublishing = true)) }
                commands(
                    RecipeDetailCommand.Publish(
                        isOwnedByUser = state.isOwnedByCurrentUser,
                        recipe = draft,
                        isFavorite = state.isFavorite,
                    ),
                )
            }

            RecipeDetailEvent.Ui.Retry -> {
                state { copy(content = RecipeDetailState.Content.Loading) }
                commands(RecipeDetailCommand.Load(recipeId = state.recipeId, mealRecordId = state.mealRecordId))
            }

            is RecipeDetailEvent.Internal.Loaded -> {
                val rec = event.mealRecord
                val r = event.recipe
                if (r != null) {
                    val computedPer100g = if (r.ingredients.isNotEmpty()) {
                        RecipeNutritionCalculator.calculateSummary(r.ingredients).nutritionPer100g
                    } else {
                        r.nutrition
                    }
                    val hasManualDiff = r.ingredients.isNotEmpty() && (
                        kotlin.math.abs(r.nutrition.calories - computedPer100g.calories) > 1.0 ||
                            kotlin.math.abs(r.nutrition.proteins - computedPer100g.proteins) > 0.5 ||
                            kotlin.math.abs(r.nutrition.fats - computedPer100g.fats) > 0.5 ||
                            kotlin.math.abs(r.nutrition.carbs - computedPer100g.carbs) > 0.5
                        )
                    val initialPortion = rec?.weightGrams?.takeIf { it > 0.0 }
                        ?: if (r.totalWeightGrams > 0.0 && r.servingsCount > 0) r.totalWeightGrams / r.servingsCount else 100.0
                    val updatedIngredients = r.ingredients.map { ing ->
                        val unitPrice = ing.productId?.let { event.ingredientUnitPrices[it] }
                        val cost = unitPrice?.let {
                            Money.fromMinor((it.amountMinor * (ing.weightGrams / 100.0)).roundToLong())
                        } ?: ing.cost
                        ing.copy(cost = cost)
                    }

                    state {
                        copy(
                            recipeId = r.id,
                            currentUserId = event.currentUserId,
                            authorId = r.authorId,
                            authorType = r.authorType,
                            originRecipeId = r.originRecipeId,
                            visibility = r.visibility,
                            version = r.version,
                            isFavorite = event.isFavorite,
                            dailyTargetCalories = event.dailyTargetCalories.coerceAtLeast(1),
                            title = r.title,
                            description = r.description.orEmpty(),
                            instructions = r.instructions.orEmpty(),
                            servingsCount = r.servingsCount.coerceAtLeast(1),
                            cookingTimeMinutes = r.cookingTimeMinutes.coerceAtLeast(0),
                            ingredients = updatedIngredients,
                            ingredientUnitPrices = event.ingredientUnitPrices,
                            portionGrams = initialPortion,
                            targetMealType = rec?.mealType ?: r.mealType,
                            manualNutritionOverride = hasManualDiff,
                            caloriesPer100gInput = NutritionFormatter.formatMacroValue(r.nutrition.calories),
                            proteinsPer100gInput = NutritionFormatter.formatMacroValue(r.nutrition.proteins),
                            fatsPer100gInput = NutritionFormatter.formatMacroValue(r.nutrition.fats),
                            carbsPer100gInput = NutritionFormatter.formatMacroValue(r.nutrition.carbs),
                            fallbackTotalWeightGrams = r.totalWeightGrams,
                            fallbackCostMinor = r.estimatedCost.amountMinor,
                            originalRecipe = r,
                            originalMealRecord = rec,
                            content = RecipeDetailState.Content.Ready(),
                        )
                    }
                } else if (rec != null) {
                    val factor = if (rec.weightGrams > 0.0) 100.0 / rec.weightGrams else 1.0
                    state {
                        copy(
                            currentUserId = event.currentUserId,
                            isFavorite = event.isFavorite,
                            dailyTargetCalories = event.dailyTargetCalories.coerceAtLeast(1),
                            title = rec.nameSnapshot,
                            portionGrams = rec.weightGrams.takeIf { it > 0.0 } ?: 100.0,
                            targetMealType = rec.mealType,
                            manualNutritionOverride = true,
                            caloriesPer100gInput = NutritionFormatter.formatMacroValue(rec.nutrition.calories * factor),
                            proteinsPer100gInput = NutritionFormatter.formatMacroValue(rec.nutrition.proteins * factor),
                            fatsPer100gInput = NutritionFormatter.formatMacroValue(rec.nutrition.fats * factor),
                            carbsPer100gInput = NutritionFormatter.formatMacroValue(rec.nutrition.carbs * factor),
                            fallbackTotalWeightGrams = rec.weightGrams,
                            fallbackCostMinor = rec.cost?.amountMinor ?: 0L,
                            originalMealRecord = rec,
                            content = RecipeDetailState.Content.Ready(),
                        )
                    }
                } else {
                    state {
                        copy(
                            currentUserId = event.currentUserId,
                            dailyTargetCalories = event.dailyTargetCalories.coerceAtLeast(1),
                            content = RecipeDetailState.Content.Ready(),
                        )
                    }
                }
            }

            is RecipeDetailEvent.Internal.LoadFailed -> {
                val message = event.error.message?.takeIf { it.isNotBlank() }
                    ?: "Не удалось загрузить рецепт"
                state { copy(content = RecipeDetailState.Content.Error(message)) }
            }

            is RecipeDetailEvent.Internal.IngredientPriceResolved -> {
                val nextPrices = state.ingredientUnitPrices + (event.productId to event.unitPrice)
                val nextList = state.ingredients.map { ing ->
                    if (ing.productId == event.productId) {
                        ing.copy(
                            cost = Money.fromMinor(
                                (event.unitPrice.amountMinor * (ing.weightGrams / 100.0)).roundToLong(),
                            ),
                        )
                    } else {
                        ing
                    }
                }
                state { copy(ingredientUnitPrices = nextPrices, ingredients = nextList) }
            }

            is RecipeDetailEvent.Internal.FavoriteToggled -> {
                state { copy(isFavorite = event.isFavorite) }
                val msg = if (event.isFavorite) "Рецепт добавлен в избранное" else "Удалено из избранного"
                news(RecipeDetailNews.ShowSnackbar(msg))
            }

            is RecipeDetailEvent.Internal.Saved -> {
                val saved = event.recipe
                state {
                    copy(
                        recipeId = saved.id,
                        authorId = saved.authorId ?: currentUserId,
                        authorType = saved.authorType,
                        originRecipeId = saved.originRecipeId,
                        visibility = saved.visibility,
                        version = saved.version,
                        originalRecipe = saved,
                        originalMealRecord = event.updatedMealRecord ?: originalMealRecord,
                        content = RecipeDetailState.Content.Ready(),
                    )
                }
                if (event.updatedMealRecord != null) {
                    news(
                        RecipeDetailNews.DiaryEntryUpdated(event.updatedMealRecord),
                        RecipeDetailNews.ShowSnackbar("Изменения сохранены"),
                    )
                } else {
                    news(
                        RecipeDetailNews.SavedAndUpdated(saved.id),
                        RecipeDetailNews.ShowSnackbar("Рецепт сохранён"),
                    )
                }
            }

            is RecipeDetailEvent.Internal.Published -> {
                val pub = event.recipe
                state {
                    copy(
                        recipeId = pub.id,
                        authorId = pub.authorId ?: currentUserId,
                        visibility = pub.visibility,
                        version = pub.version,
                        originalRecipe = pub,
                        content = RecipeDetailState.Content.Ready(),
                    )
                }
                news(RecipeDetailNews.ShowSnackbar("Рецепт опубликован в общий каталог"))
            }

            is RecipeDetailEvent.Internal.Forked -> {
                val forked = event.recipe
                state {
                    copy(
                        recipeId = forked.id,
                        isEditable = true,
                        authorId = forked.authorId ?: currentUserId,
                        authorType = forked.authorType,
                        originRecipeId = forked.originRecipeId,
                        visibility = forked.visibility,
                        version = forked.version,
                        isFavorite = true,
                        title = forked.title,
                        originalRecipe = forked,
                        content = RecipeDetailState.Content.Ready(),
                    )
                }
                news(RecipeDetailNews.ShowSnackbar("Рецепт добавлен в «Избранное» для редактирования"))
            }

            is RecipeDetailEvent.Internal.AddedToDiary -> {
                state { copy(content = RecipeDetailState.Content.Ready()) }
                news(
                    RecipeDetailNews.DiaryEntryAdded(event.record),
                    RecipeDetailNews.ShowSnackbar("Добавлено в рацион"),
                )
            }

            is RecipeDetailEvent.Internal.ActionFailed -> {
                val message = event.error.message?.takeIf { it.isNotBlank() }
                    ?: "Не удалось выполнить операцию"
                state {
                    copy(
                        content = if (content is RecipeDetailState.Content.Ready) {
                            RecipeDetailState.Content.Ready()
                        } else {
                            content
                        },
                    )
                }
                news(RecipeDetailNews.ShowSnackbar(message))
            }
        }
    }

    private inline fun NextBuilder<RecipeDetailState, RecipeDetailCommand, RecipeDetailNews>.ifEditable(
        transform: RecipeDetailState.() -> RecipeDetailState,
    ) {
        if (!state.isEditable) return
        state(transform)
    }

    private fun NextBuilder<RecipeDetailState, RecipeDetailCommand, RecipeDetailNews>.applyIngredientsUpdate(
        nextList: List<RecipeIngredient>,
        nextPrices: Map<ProductId, Money>,
    ) {
        val summary = RecipeNutritionCalculator.calculateSummary(nextList)
        state {
            if (manualNutritionOverride) {
                copy(ingredients = nextList, ingredientUnitPrices = nextPrices)
            } else {
                copy(
                    ingredients = nextList,
                    ingredientUnitPrices = nextPrices,
                    caloriesPer100gInput = NutritionFormatter.formatMacroValue(summary.nutritionPer100g.calories),
                    proteinsPer100gInput = NutritionFormatter.formatMacroValue(summary.nutritionPer100g.proteins),
                    fatsPer100gInput = NutritionFormatter.formatMacroValue(summary.nutritionPer100g.fats),
                    carbsPer100gInput = NutritionFormatter.formatMacroValue(summary.nutritionPer100g.carbs),
                )
            }
        }
    }

    companion object {
        fun buildDraftRecipe(s: RecipeDetailState): Recipe {
            val summary = RecipeNutritionCalculator.calculateSummary(s.ingredients)
            val totalWeight = if (summary.totalWeightGrams > 0.0) {
                summary.totalWeightGrams
            } else {
                s.fallbackTotalWeightGrams.coerceAtLeast(if (s.ingredients.isEmpty()) s.portionGrams else 0.0)
            }

            val per100g = if (s.manualNutritionOverride || s.ingredients.isEmpty()) {
                NutritionFacts(
                    calories = parseDecimal(s.caloriesPer100gInput) ?: summary.nutritionPer100g.calories,
                    proteins = parseDecimal(s.proteinsPer100gInput) ?: summary.nutritionPer100g.proteins,
                    fats = parseDecimal(s.fatsPer100gInput) ?: summary.nutritionPer100g.fats,
                    carbs = parseDecimal(s.carbsPer100gInput) ?: summary.nutritionPer100g.carbs,
                )
            } else {
                summary.nutritionPer100g
            }

            val totalCostMinor = if (s.ingredients.isNotEmpty()) {
                val sumCost = s.ingredients.sumOf { ing ->
                    ing.cost?.amountMinor
                        ?: ing.productId?.let { s.ingredientUnitPrices[it] }?.let { unit ->
                            (unit.amountMinor * (ing.weightGrams / 100.0)).roundToLong()
                        }
                        ?: 0L
                }
                if (sumCost > 0L) sumCost else s.fallbackCostMinor
            } else {
                s.fallbackCostMinor
            }

            return Recipe(
                id = s.recipeId ?: RecipeId(""),
                title = s.title.trim(),
                authorType = s.authorType,
                authorId = s.authorId,
                originRecipeId = s.originRecipeId,
                description = s.description.trim().ifEmpty { null },
                instructions = s.instructions.trim().ifEmpty { null },
                visibility = s.visibility,
                servingsCount = s.servingsCount.coerceAtLeast(1),
                totalWeightGrams = totalWeight,
                nutrition = per100g,
                mealType = s.targetMealType,
                ingredients = s.ingredients,
                estimatedCost = Money.fromMinor(totalCostMinor),
                cookingTimeMinutes = s.cookingTimeMinutes.coerceAtLeast(0),
                version = s.version,
                overrideNutrition = s.manualNutritionOverride || s.ingredients.isEmpty(),
            )
        }

        fun parseDecimal(raw: String): Double? =
            raw.trim().replace(',', '.').takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    }
}
