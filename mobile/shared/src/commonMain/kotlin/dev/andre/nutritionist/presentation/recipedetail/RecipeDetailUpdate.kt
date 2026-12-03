package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.domain.model.asOwnCopy
import dev.andre.nutritionist.domain.model.hasSameContentAs
import dev.andre.nutritionist.domain.model.isPendingUpload
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.model.CustomTag
import dev.andre.nutritionist.domain.calculator.ProductPriceCalculator
import dev.andre.nutritionist.domain.calculator.RecipeNutritionCalculator
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Price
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

import dev.andre.nutritionist.presentation.model.DetailPlanPicker
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter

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
                            portionGrams = 0.0,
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
                            isMealTypeChosen = event.mealType != null,
                            dateEpochMs = event.dateEpochMs,
                            portionGrams = initialPortion,
                            content = RecipeDetailState.Content.Loading,
                        )
                    }
                    commands(RecipeDetailCommand.Load(recipeId = event.recipeId, mealRecordId = event.mealRecordId, isEditable = event.isEditable))
                }
            }

            is RecipeDetailEvent.Ui.TitleChanged -> ifEditable { copy(title = event.value) }
            is RecipeDetailEvent.Ui.DescriptionChanged -> ifEditable { copy(description = event.value) }
            is RecipeDetailEvent.Ui.InstructionsChanged -> ifEditable { copy(instructions = event.value) }
            is RecipeDetailEvent.Ui.MealTypeSelected -> state { copy(targetMealType = event.mealType, isMealTypeChosen = true) }
            is RecipeDetailEvent.Ui.CookingTimeChanged -> ifEditable { copy(cookingTimeMinutes = event.minutes.coerceAtLeast(0)) }

            is RecipeDetailEvent.Ui.ServingsDelta -> ifEditable {
                val updated = copy(servingsCount = (servingsCount + event.delta).coerceIn(1, 20))
                if (isCreating) updated.copy(portionGrams = updated.basePortionGrams * draftPortionMultiplier) else updated
            }

            is RecipeDetailEvent.Ui.PortionDelta -> {
                if (state.basePortionGrams <= 0.0) return
                state {
                    val multiplier = (portionGrams / basePortionGrams + event.delta).coerceIn(0.5, 20.0)
                    copy(portionGrams = basePortionGrams * multiplier, draftPortionMultiplier = multiplier)
                }
            }

            is RecipeDetailEvent.Ui.CaloriesChanged,
            is RecipeDetailEvent.Ui.ProteinsChanged,
            is RecipeDetailEvent.Ui.FatsChanged,
            is RecipeDetailEvent.Ui.CarbsChanged,
            RecipeDetailEvent.Ui.ResetManualNutritionClicked -> Unit

            is RecipeDetailEvent.Ui.IngredientAdded -> {
                if (!state.isEditable) return
                val product = event.product
                val weight = event.weightGrams.coerceAtLeast(1.0)
                val priceObj = product.prices.firstOrNull()?.price
                val unitPrice = priceObj?.amount
                val updatedUnitPrices = if (unitPrice != null) {
                    state.ingredientUnitPrices + (product.id to unitPrice)
                } else {
                    state.ingredientUnitPrices
                }
                val updatedPrices = if (priceObj != null) {
                    state.ingredientPrices + (product.id to priceObj)
                } else {
                    state.ingredientPrices
                }
                val newIng = RecipeIngredient(
                    id = RecipeIngredientId(Uuid.random().toString()),
                    productId = product.id,
                    name = product.name,
                    weightGrams = weight,
                    nutritionPer100g = product.nutritionPer100g,
                    cost = priceObj?.let { ProductPriceCalculator.calculatePortionCost(it, weight) },
                )
                val nextList = state.ingredients + newIng
                applyIngredientsUpdate(nextList, updatedUnitPrices, updatedPrices)
                if (priceObj == null && product.id.raw.isNotBlank()) {
                    commands(RecipeDetailCommand.ResolveIngredientPrice(product.id))
                }
            }

            is RecipeDetailEvent.Ui.IngredientWeightChanged -> {
                if (!state.isEditable) return
                val newWeight = event.weightGrams.coerceIn(1.0, 5000.0)
                val nextList = state.ingredients.map { ing ->
                    if (ing.id == event.ingredientId) {
                        val priceObj = ing.productId?.let { pid ->
                            state.ingredientPrices[pid]
                                ?: state.ingredientUnitPrices[pid]?.let { Price(amount = it, unit = "KG") }
                        }
                        val cost = priceObj?.let { ProductPriceCalculator.calculatePortionCost(it, newWeight) }
                        ing.copy(weightGrams = newWeight, cost = cost)
                    } else {
                        ing
                    }
                }
                applyIngredientsUpdate(nextList, state.ingredientUnitPrices, state.ingredientPrices)
            }

            is RecipeDetailEvent.Ui.IngredientRemoved -> {
                if (!state.isEditable) return
                val index = state.ingredients.indexOfFirst { it.id == event.ingredientId }
                if (index < 0) return
                val removed = state.ingredients[index]
                val nextList = state.ingredients.toMutableList().apply { removeAt(index) }
                applyIngredientsUpdate(nextList, state.ingredientUnitPrices, state.ingredientPrices)
                state {
                    copy(
                        lastRemovedIngredient = RecipeDetailState.RemovedIngredientSnapshot(
                            ingredient = removed,
                            index = index,
                        ),
                    )
                }
                news(RecipeDetailNews.ShowUndoRemoveIngredient("Ингредиент «${removed.name}» удалён"))
            }

            RecipeDetailEvent.Ui.UndoRemoveIngredient -> {
                if (!state.isEditable) return
                val snapshot = state.lastRemovedIngredient ?: return
                val restoredList = state.ingredients.toMutableList().apply {
                    add(snapshot.index.coerceIn(0, size), snapshot.ingredient)
                }
                state { copy(lastRemovedIngredient = null) }
                applyIngredientsUpdate(restoredList, state.ingredientUnitPrices, state.ingredientPrices)
                news(RecipeDetailNews.ShowSnackbar("Ингредиент возвращён"))
            }

            is RecipeDetailEvent.Ui.IngredientClicked -> {
                val productId = state.ingredients.firstOrNull { it.id == event.ingredientId }?.productId ?: return
                news(RecipeDetailNews.NavigateToIngredient(productId))
            }

            RecipeDetailEvent.Ui.AddIngredientClicked -> {
                if (!state.isEditable) return
                news(RecipeDetailNews.NavigateToPickIngredient)
            }

            RecipeDetailEvent.Ui.ToggleFavorite -> {
                // Новый рецепт, ещё не сохранённый, целиком становится своим: в «Избранное» уходит не пустой снимок.
                if (state.recipeId == null && state.mealRecordId == null && !state.isFavorite) {
                    val ready = state.content as? RecipeDetailState.Content.Ready ?: return
                    if (ready.isSaving) return
                    if (state.title.isBlank()) {
                        news(RecipeDetailNews.ShowSnackbar("Введите название рецепта"))
                        return
                    }
                    val newRecipe = buildDraftRecipe(state)
                    state { copy(isFavorite = true, content = ready.copy(isSaving = true)) }
                    commands(saveCommand(state, newRecipe, null).copy(isFavorite = true, persistDraft = true))
                    return
                }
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

            is RecipeDetailEvent.Ui.AddToDiaryConfirmed -> {
                val ready = state.content as? RecipeDetailState.Content.Ready ?: return
                if (ready.isLoggingToDiary || state.title.isBlank()) return
                val updatedState = state.copy(
                    targetMealType = event.mealType,
                    dateEpochMs = event.dateEpochMs,
                )
                val draft = buildDraftRecipe(updatedState)
                state {
                    updatedState.copy(content = ready.copy(isLoggingToDiary = true))
                }
                commands(
                    RecipeDetailCommand.AddToDiary(
                        recipe = draft,
                        portionGrams = updatedState.portionGrams,
                        mealType = event.mealType,
                        dateEpochMs = event.dateEpochMs,
                        additionalDatesEpochMs = event.additionalDatesEpochMs,
                    ),
                )
            }

            RecipeDetailEvent.Ui.ForkToMineClicked -> {
                val ready = state.content as? RecipeDetailState.Content.Ready ?: return
                val originId = state.recipeId ?: return
                if (ready.isSaving) return
                state { copy(content = ready.copy(isSaving = true)) }
                commands(
                    RecipeDetailCommand.ForkToMine(
                        originId = originId,
                        newTitle = state.title.takeIf { it.isNotBlank() },
                        localCopy = copyOf(state, buildDraftRecipe(state), originId),
                    ),
                )
            }

            RecipeDetailEvent.Ui.OpenOwnCopyClicked ->
                state.ownCopyId?.let { news(RecipeDetailNews.OpenRecipe(it)) }

            RecipeDetailEvent.Ui.OpenPlans -> {
                state { copy(planPicker = DetailPlanPicker.Loading) }
                commands(RecipeDetailCommand.LoadPlans)
            }

            RecipeDetailEvent.Ui.ClosePlans -> state { copy(planPicker = DetailPlanPicker.Closed) }

            is RecipeDetailEvent.Ui.PhotoChanged -> {
                val originId = state.recipeId
                val ready = state.content as? RecipeDetailState.Content.Ready
                val isNewPhoto = event.imageId != state.imageId
                if (state.isCopiedOnChange && originId != null && ready != null && isNewPhoto) {
                    // Фото чужого рецепта не меняется: оно достаётся копии, которая тут же сохраняется.
                    val copy = copyOf(state, buildDraftRecipe(state).copy(imageId = event.imageId), originId)
                    state { copy(imageId = event.imageId, content = ready.copy(isSaving = true)) }
                    commands(saveCommand(state, copy, originId))
                } else {
                    // Новое фото своей опубликованной карточки снимает её с публикации, как и на сервере.
                    val isUnpublished = isNewPhoto && originId != null && state.isOwnedByCurrentUser &&
                        state.visibility == ContentVisibility.PUBLIC
                    state {
                        copy(
                            imageId = event.imageId,
                            originalRecipe = originalRecipe?.copy(imageId = event.imageId),
                            visibility = if (isUnpublished) ContentVisibility.PRIVATE else visibility,
                        )
                    }
                    if (isUnpublished) {
                        news(RecipeDetailNews.ShowSnackbar("Рецепт снят с публикации: изменилось фото"))
                    }
                }
            }

            is RecipeDetailEvent.Ui.DietTagToggled -> ifEditable {
                copy(dietTags = if (event.tag in dietTags) dietTags - event.tag else dietTags + event.tag)
            }

            is RecipeDetailEvent.Ui.TagInputChanged -> ifEditable {
                copy(tagInput = event.input.take(CustomTag.MAX_LENGTH + 1))
            }

            RecipeDetailEvent.Ui.CustomTagAdded -> ifEditable {
                val added = extraTags.adding(CustomTag.normalize(tagInput))
                // Непринятый ввод остаётся, чтобы его можно было поправить.
                if (added == extraTags) this else copy(extraTags = added, tagInput = "")
            }

            is RecipeDetailEvent.Ui.CustomTagRemoved -> ifEditable { copy(extraTags = extraTags.removing(event.tag)) }

            is RecipeDetailEvent.Ui.AutoTagToggled -> ifEditable { copy(extraTags = extraTags.toggling(event.tag)) }

            RecipeDetailEvent.Ui.SaveClicked, is RecipeDetailEvent.Ui.AddToPlansConfirmed -> {
                val placement = (event as? RecipeDetailEvent.Ui.AddToPlansConfirmed)?.placement
                val ready = state.content as? RecipeDetailState.Content.Ready ?: return
                if ((placement == null && !state.isEditable) || ready.isSaving) return
                if (state.title.isBlank()) {
                    news(RecipeDetailNews.ShowSnackbar("Введите название рецепта"))
                    return
                }
                val draft = buildDraftRecipe(state)
                // «В планы» из записи дневника ничего не меняет ни в дневнике, ни в самой карточке.
                val isOnlyPlanning = placement != null && state.mealRecordId != null
                val originId = state.recipeId
                val isPersisted = state.isEditable && !isOnlyPlanning && isCardChanged(state)
                val copiedFrom = originId.takeIf { isPersisted && state.isCopiedOnChange }
                val saved = if (copiedFrom != null) copyOf(state, draft, copiedFrom) else draft
                state { copy(content = ready.copy(isSaving = true)) }
                commands(
                    saveCommand(state, saved, copiedFrom).copy(
                        originalMealRecord = state.originalMealRecord.takeUnless { isOnlyPlanning },
                        placement = placement,
                        persistDraft = isPersisted,
                    ),
                )
            }

            RecipeDetailEvent.Ui.UnpublishClicked -> {
                val ready = state.content as? RecipeDetailState.Content.Ready ?: return
                val id = state.recipeId ?: return
                if (!state.isOwnedByCurrentUser || ready.isPublishing) return
                if (state.visibility != ContentVisibility.PUBLIC) return
                state { copy(content = ready.copy(isPublishing = true)) }
                commands(RecipeDetailCommand.Unpublish(id))
            }

            RecipeDetailEvent.Ui.PublishClicked -> {
                val ready = state.content as? RecipeDetailState.Content.Ready ?: return
                // Чужой рецепт публиковать нечего: сначала появляется своя копия.
                if (!state.isEditable || state.isCopiedOnChange || ready.isPublishing) return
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

            RecipeDetailEvent.Ui.DeleteFromDiaryClicked -> {
                val mealId = state.mealRecordId ?: return
                val ready = state.content as? RecipeDetailState.Content.Ready ?: return
                if (ready.isSaving) return
                state { copy(content = ready.copy(isSaving = true)) }
                commands(RecipeDetailCommand.DeleteFromDiary(mealId))
            }

            RecipeDetailEvent.Ui.BackRequested -> {
                val ready = state.content as? RecipeDetailState.Content.Ready
                if (ready == null || state.leaveFailed) {
                    news(RecipeDetailNews.Leave)
                    return
                }
                if (ready.isSaving) {
                    state { copy(isLeaving = true) }
                    return
                }
                val command = autoSaveCommand(state)
                if (command == null) {
                    news(RecipeDetailNews.Leave)
                    return
                }
                state { copy(isLeaving = true, content = ready.copy(isSaving = true)) }
                commands(command)
            }

            RecipeDetailEvent.Ui.Retry -> {
                state { copy(content = RecipeDetailState.Content.Loading) }
                commands(RecipeDetailCommand.Load(recipeId = state.recipeId, mealRecordId = state.mealRecordId, isEditable = state.isEditable))
            }

            is RecipeDetailEvent.Internal.PlansLoaded -> {
                if (state.planPicker == DetailPlanPicker.Loading) state { copy(planPicker = event.picker) }
            }

            RecipeDetailEvent.Internal.AddedToPlans -> {
                state { copy(planPicker = DetailPlanPicker.Closed, content = RecipeDetailState.Content.Ready()) }
                // Сначала переход: показ сообщения задержал бы возврат к плану.
                news(RecipeDetailNews.AddedToPlans, RecipeDetailNews.ShowSnackbar("Добавлено в мои планы"))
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
                    val effectivePrices: Map<ProductId, Price> = event.ingredientPrices.ifEmpty {
                        event.ingredientUnitPrices.mapValues { (_, money) -> Price(amount = money, unit = "KG") }
                    }
                    val initialPortion = rec?.weightGrams?.takeIf { it > 0.0 }
                        ?: if (r.totalWeightGrams > 0.0 && r.servingsCount > 0) r.totalWeightGrams / r.servingsCount else 100.0
                    val updatedIngredients = r.ingredients.map { ing ->
                        val priceObj = ing.productId?.let { effectivePrices[it] }
                        val cost = priceObj?.let { ProductPriceCalculator.calculatePortionCost(it, ing.weightGrams) }
                            ?: ing.cost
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
                            dailyGoal = event.dailyGoal,
                            title = r.title,
                            description = r.description.orEmpty(),
                            instructions = r.instructions.orEmpty(),
                            dietTags = r.tags,
                            extraTags = r.extraTags,
                            tagInput = "",
                            imageId = r.imageId,
                            servingsCount = r.servingsCount.coerceAtLeast(1),
                            cookingTimeMinutes = r.cookingTimeMinutes.coerceAtLeast(0),
                            ingredients = updatedIngredients,
                            ingredientUnitPrices = event.ingredientUnitPrices,
                            ingredientPrices = effectivePrices,
                            portionGrams = initialPortion,
                            // Слот, выбранный в дневнике или на экране, важнее категории самого блюда.
                            targetMealType = rec?.mealType ?: if (isMealTypeChosen) targetMealType else r.mealType,
                            manualNutritionOverride = false,
                            caloriesPer100gInput = NutritionFormatter.formatMacroValue(computedPer100g.calories),
                            proteinsPer100gInput = NutritionFormatter.formatMacroValue(computedPer100g.proteins),
                            fatsPer100gInput = NutritionFormatter.formatMacroValue(computedPer100g.fats),
                            carbsPer100gInput = NutritionFormatter.formatMacroValue(computedPer100g.carbs),
                            fallbackTotalWeightGrams = r.totalWeightGrams,
                            fallbackCostMinor = r.estimatedCost.amountMinor,
                            originalRecipe = r,
                            originalMealRecord = rec,
                            copyId = event.copyId,
                            ownCopyId = event.ownCopyId,
                            content = RecipeDetailState.Content.Ready(),
                        ).withLoadedDraft()
                    }
                } else if (rec != null) {
                    val factor = if (rec.weightGrams > 0.0) 100.0 / rec.weightGrams else 1.0
                    state {
                        copy(
                            currentUserId = event.currentUserId,
                            isFavorite = event.isFavorite,
                            dailyTargetCalories = event.dailyTargetCalories.coerceAtLeast(1),
                            dailyGoal = event.dailyGoal,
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
                            dailyGoal = event.dailyGoal,
                            content = RecipeDetailState.Content.Ready(),
                        )
                    }
                }
            }

            is RecipeDetailEvent.Internal.LoadFailed -> {
                val message = ErrorMessageFormatter.format(event.error, "Не удалось загрузить рецепт")
                state { copy(content = RecipeDetailState.Content.Error(message)) }
            }

            is RecipeDetailEvent.Internal.IngredientPriceResolved -> {
                val nextUnitPrices = state.ingredientUnitPrices + (event.productId to event.unitPrice)
                val nextPrices = state.ingredientPrices + (event.productId to event.price)
                val nextList = state.ingredients.map { ing ->
                    if (ing.productId == event.productId) {
                        ing.copy(
                            cost = ProductPriceCalculator.calculatePortionCost(event.price, ing.weightGrams),
                        )
                    } else {
                        ing
                    }
                }
                state {
                    copy(
                        ingredientUnitPrices = nextUnitPrices,
                        ingredientPrices = nextPrices,
                        ingredients = nextList,
                    )
                }
            }

            is RecipeDetailEvent.Internal.FavoriteToggled -> {
                state { copy(isFavorite = event.isFavorite) }
                val msg = if (event.isFavorite) "Рецепт добавлен в избранное" else "Удалено из избранного"
                news(RecipeDetailNews.ShowSnackbar(msg))
            }

            is RecipeDetailEvent.Internal.Saved -> {
                val isLeaving = state.isLeaving
                val saved = event.recipe
                val isUnpublished = event.copiedFrom == null && state.recipeId == saved.id &&
                    state.visibility == ContentVisibility.PUBLIC && saved.visibility != ContentVisibility.PUBLIC
                state {
                    copy(
                        recipeId = saved.id,
                        authorId = saved.authorId ?: currentUserId,
                        authorType = saved.authorType,
                        originRecipeId = saved.originRecipeId,
                        visibility = saved.visibility,
                        version = saved.version,
                        originalRecipe = saved,
                        dietTags = saved.tags,
                        extraTags = saved.extraTags,
                        tagInput = "",
                        // Ещё не отправленное фото новее того, что вернулось с рецептом.
                        imageId = imageId?.takeIf { it.isPendingUpload } ?: saved.imageId,
                        ownCopyId = null,
                        originalMealRecord = event.updatedMealRecord ?: originalMealRecord,
                        content = RecipeDetailState.Content.Ready(),
                    ).withLoadedDraft()
                }
                val message = when {
                    event.copiedFrom != null -> "Сохранена ваша копия. Оригинал не изменился"
                    isUnpublished -> "Изменения сохранены. Рецепт снят с публикации"
                    event.updatedMealRecord != null -> "Изменения сохранены"
                    state.isFavorite -> "Рецепт сохранён и добавлен в избранное"
                    else -> "Рецепт сохранён"
                }
                if (isLeaving) {
                    state { copy(isLeaving = false) }
                    val record = event.updatedMealRecord
                    news(if (record != null) RecipeDetailNews.DiaryEntryUpdated(record) else RecipeDetailNews.Leave)
                } else if (event.updatedMealRecord != null) {
                    news(
                        RecipeDetailNews.DiaryEntryUpdated(event.updatedMealRecord),
                        RecipeDetailNews.ShowSnackbar(message),
                    )
                } else {
                    news(
                        RecipeDetailNews.SavedAndUpdated(saved.id),
                        RecipeDetailNews.ShowSnackbar(message),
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

            is RecipeDetailEvent.Internal.Unpublished -> {
                state {
                    copy(
                        visibility = event.recipe.visibility,
                        version = event.recipe.version,
                        originalRecipe = originalRecipe?.copy(
                            visibility = event.recipe.visibility,
                            version = event.recipe.version,
                        ),
                        content = RecipeDetailState.Content.Ready(),
                    )
                }
                news(RecipeDetailNews.ShowSnackbar("Рецепт снят с публикации"))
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
                        dietTags = forked.tags,
                        extraTags = forked.extraTags,
                        tagInput = "",
                        imageId = forked.imageId,
                        originalRecipe = forked,
                        ownCopyId = null,
                        content = RecipeDetailState.Content.Ready(),
                    ).withLoadedDraft()
                }
                news(RecipeDetailNews.ShowSnackbar("Ваша копия добавлена в «Избранное»"))
            }

            is RecipeDetailEvent.Internal.AddedToDiary -> {
                state { copy(content = RecipeDetailState.Content.Ready()) }
                news(
                    RecipeDetailNews.DiaryEntryAdded(event.record),
                    RecipeDetailNews.ShowSnackbar("Добавлено в рацион"),
                )
            }

            RecipeDetailEvent.Internal.DiaryEntryDeleted -> {
                val deleted = state.originalMealRecord
                state { copy(content = RecipeDetailState.Content.Ready()) }
                news(
                    RecipeDetailNews.DiaryEntryDeleted(deleted),
                    RecipeDetailNews.ShowSnackbar("Блюдо удалено из дневника"),
                )
            }

            is RecipeDetailEvent.Internal.ActionFailed -> {
                if (state.isLeaving) state { copy(isLeaving = false, leaveFailed = true) }
                val message = ErrorMessageFormatter.format(event.error, "Не удалось выполнить операцию")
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

    /** Что сохранить при уходе с рецепта; null — изменений нет или сохранять нечего. */
    private fun autoSaveCommand(state: RecipeDetailState): RecipeDetailCommand.Save? {
        if (state.title.isBlank()) return null
        val record = state.originalMealRecord
        val isRecordMoved = record != null &&
            (state.portionGrams != record.weightGrams || state.targetMealType != record.mealType)
        val isCardEdited = state.isEditable && when {
            state.recipeId != null -> isCardChanged(state)
            // Запись без карточки: изменением считается новое название.
            record != null -> state.title != record.nameSnapshot
            // Новый рецепт добавляется явно, а не при уходе.
            else -> false
        }
        if (!isCardEdited && (!isRecordMoved || record == null)) return null
        val draft = buildDraftRecipe(state)
        val copiedFrom = state.recipeId?.takeIf { isCardEdited && state.isCopiedOnChange }
        val saved = if (copiedFrom != null) copyOf(state, draft, copiedFrom) else draft
        return saveCommand(state, saved, copiedFrom).copy(
            originalMealRecord = record?.copy(mealType = state.targetMealType),
            persistDraft = isCardEdited,
        )
    }

    private fun saveCommand(state: RecipeDetailState, recipe: Recipe, copiedFrom: RecipeId?) =
        RecipeDetailCommand.Save(
            isCreateMode = state.recipeId == null,
            isOwnedByUser = state.isOwnedByCurrentUser,
            recipe = recipe,
            portionGrams = state.portionGrams,
            mealType = state.targetMealType,
            originalMealRecord = state.originalMealRecord,
            isFavorite = state.isFavorite,
            copiedFrom = copiedFrom,
        )

    private fun copyOf(state: RecipeDetailState, draft: Recipe, originId: RecipeId) =
        draft.asOwnCopy(state.copyId ?: RecipeId(""), state.currentUserId, source = originId)

    private fun isCardChanged(state: RecipeDetailState): Boolean {
        if (state.recipeId == null) return true
        val shown = state.loadedDraft ?: return false
        return !buildDraftRecipe(state).hasSameContentAs(shown)
    }

    private fun RecipeDetailState.withLoadedDraft(): RecipeDetailState = copy(loadedDraft = buildDraftRecipe(this))

    private inline fun NextBuilder<RecipeDetailState, RecipeDetailCommand, RecipeDetailNews>.ifEditable(
        transform: RecipeDetailState.() -> RecipeDetailState,
    ) {
        if (!state.isEditable) return
        state(transform)
    }

    private fun NextBuilder<RecipeDetailState, RecipeDetailCommand, RecipeDetailNews>.applyIngredientsUpdate(
        nextList: List<RecipeIngredient>,
        nextUnitPrices: Map<ProductId, Money>,
        nextPrices: Map<ProductId, Price>,
    ) {
        val summary = RecipeNutritionCalculator.calculateSummary(nextList)
        state {
            copy(
                ingredients = nextList,
                portionGrams = if (isCreating) summary.totalWeightGrams / servingsCount * draftPortionMultiplier else portionGrams,
                ingredientUnitPrices = nextUnitPrices,
                ingredientPrices = nextPrices,
                manualNutritionOverride = false,
                caloriesPer100gInput = NutritionFormatter.formatMacroValue(summary.nutritionPer100g.calories),
                proteinsPer100gInput = NutritionFormatter.formatMacroValue(summary.nutritionPer100g.proteins),
                fatsPer100gInput = NutritionFormatter.formatMacroValue(summary.nutritionPer100g.fats),
                carbsPer100gInput = NutritionFormatter.formatMacroValue(summary.nutritionPer100g.carbs),
            )
        }
    }

    companion object {
        fun buildDraftRecipe(s: RecipeDetailState): Recipe {
            val summary = RecipeNutritionCalculator.calculateSummary(s.ingredients)
            val totalWeight = if (summary.totalWeightGrams > 0.0) {
                summary.totalWeightGrams
            } else {
                s.fallbackTotalWeightGrams
            }

            val per100g = if (s.ingredients.isNotEmpty()) {
                summary.nutritionPer100g
            } else {
                NutritionFacts(
                    calories = parseDecimal(s.caloriesPer100gInput) ?: summary.nutritionPer100g.calories,
                    proteins = parseDecimal(s.proteinsPer100gInput) ?: summary.nutritionPer100g.proteins,
                    fats = parseDecimal(s.fatsPer100gInput) ?: summary.nutritionPer100g.fats,
                    carbs = parseDecimal(s.carbsPer100gInput) ?: summary.nutritionPer100g.carbs,
                )
            }

            val totalCostMinor = if (s.ingredients.isNotEmpty()) {
                val sumCost = s.ingredients.sumOf { ing ->
                    ing.cost?.amountMinor
                        ?: ing.productId?.let { pid ->
                            s.ingredientPrices[pid]
                                ?: s.ingredientUnitPrices[pid]?.let { Price(amount = it, unit = "KG") }
                        }?.let { priceObj ->
                            ProductPriceCalculator.calculatePortionCost(priceObj, ing.weightGrams).amountMinor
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
                overrideNutrition = false,
                tags = s.dietTags,
                // Набранный, но не добавленный кнопкой хэштег тоже сохраняется.
                extraTags = s.extraTags.adding(CustomTag.normalize(s.tagInput)),
                imageId = s.imageId,
            )
        }

        fun parseDecimal(raw: String): Double? =
            raw.trim().replace(',', '.').takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    }
}
