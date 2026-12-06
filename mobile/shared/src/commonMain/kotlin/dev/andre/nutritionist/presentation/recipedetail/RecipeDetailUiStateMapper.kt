package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.calculator.RecipeNutritionCalculator
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.isHiddenFromOthers
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.presentation.formatters.MoneyFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter
import dev.andre.nutritionist.presentation.formatters.PopularityFormatter
import dev.andre.nutritionist.presentation.formatters.TagFormatter
import dev.andre.nutritionist.presentation.mappers.DetailNutritionMatrixMapper
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.presentation.formatters.DishShareFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionWarningFormatter
import dev.andre.nutritionist.domain.model.DRAFT_CARD_ID
import dev.andre.nutritionist.domain.model.RecipeId

class RecipeDetailUiStateMapper : UiStateMapper<RecipeDetailState, RecipeDetailUiState> {

    override fun map(state: RecipeDetailState): RecipeDetailUiState {
        val draft = RecipeDetailUpdate.buildDraftRecipe(state)
        val totalWeight = draft.totalWeightGrams
        val portionNutrition = RecipeNutritionCalculator.calculatePortion(
            nutritionPer100g = draft.nutrition,
            weightGrams = state.portionGrams,
        )
        val portionCost: Money? = RecipeNutritionCalculator.calculatePortionCost(
            totalCost = draft.estimatedCost,
            totalWeightGrams = totalWeight,
            portionWeightGrams = state.portionGrams,
        )
        val effectiveGoal = state.dailyGoal?.takeIf { it.targetCalories > 0 }
            ?: DetailNutritionMatrixMapper.defaultGoalForCalories(state.dailyTargetCalories)
        val matrix = DetailNutritionMatrixMapper.build(portion = portionNutrition, goal = effectiveGoal)

        val shareRatio = if (effectiveGoal.targetCalories > 0) {
            portionNutrition.calories / effectiveGoal.targetCalories.toDouble()
        } else {
            0.0
        }

        // Рецепт открыт для просмотра: состав показан на выбранную порцию, и все продукты меняются пропорционально
        // ей. Правка самого рецепта показывает его целиком.
        val scale = if (!state.isEditable && totalWeight > 0.0 && state.portionGrams > 0.0) {
            state.portionGrams / totalWeight
        } else {
            1.0
        }
        val isScaled = scale != 1.0
        val ingredientUiModels = draft.ingredients.map { ing ->
            val shownWeight = ing.weightGrams * scale
            val factor = shownWeight / 100.0
            val kcal = (ing.nutritionPer100g.calories * factor).roundToInt()
            val p = NutritionFormatter.formatMacroValue(ing.nutritionPer100g.proteins * factor)
            val f = NutritionFormatter.formatMacroValue(ing.nutritionPer100g.fats * factor)
            val cb = NutritionFormatter.formatMacroValue(ing.nutritionPer100g.carbs * factor)
            val cost = ing.cost?.takeIf { it.amountMinor > 0L }
                ?.let { MoneyFormatter.format(Money((it.amountMinor * scale).roundToLong())) }
            RecipeIngredientUiModel(
                id = ing.id,
                canOpenProduct = ing.productId != null,
                name = ing.name,
                weightGrams = ing.weightGrams,
                weightLabel = NutritionFormatter.formatGram(shownWeight),
                nutritionSummaryLabel = "$kcal ккал · Б: ${p} г · Ж: ${f} г · У: ${cb} г",
                costLabel = cost,
            )
        }

        val uiContent = when (val c = state.content) {
            RecipeDetailState.Content.Loading -> RecipeDetailUiState.Content.Loading
            is RecipeDetailState.Content.Ready -> RecipeDetailUiState.Content.Ready(
                isSaving = c.isSaving,
                isPublishing = c.isPublishing,
                isLoggingToDiary = c.isLoggingToDiary,
            )
            is RecipeDetailState.Content.Error -> RecipeDetailUiState.Content.Error(c.message)
        }

        val headerTitle = when {
            state.recipeId == null && state.mealRecordId == null -> "Новый рецепт"
            state.title.isNotBlank() -> state.title
            else -> "Рецепт"
        }

        val basePortionGrams = state.basePortionGrams
        val multiplier = if (basePortionGrams > 0.0) state.portionGrams / basePortionGrams else 1.0
        val multiplierLabel = NutritionFormatter.formatMacroValue(multiplier)
        val formattedPortionCost = portionCost?.let { MoneyFormatter.format(it) }
        val steps = state.instructions
            .lines()
            .map { it.trim().replaceFirst(Regex("^\\d+[.)]\\s*"), "") }
            .filter { it.isNotBlank() }

        val mealTitle = when (state.targetMealType) {
            MealType.BREAKFAST -> "ЗАВТРАК"
            MealType.LUNCH -> "ОБЕД"
            MealType.DINNER -> "УЖИН"
            MealType.SNACK -> "ПЕРЕКУС"
        }
        val tags = TagFormatter.labels(
            state.dietTags,
            portionNutrition,
            state.cookingTimeMinutes,
            state.extraTags,
        )

        return RecipeDetailUiState(
            planPicker = state.planPicker,
            title = state.title,
            headerTitle = headerTitle,
            headerOverline = "РЕЦЕПТ · $mealTitle",
            isCreateMode = state.recipeId == null && state.mealRecordId == null,
            isEditable = state.isEditable,
            isOwnedByCurrentUser = state.isOwnedByCurrentUser,
            isPublic = state.visibility == ContentVisibility.PUBLIC,
            isSystem = state.authorType == RecipeAuthorType.SYSTEM,
            isFavorite = state.isFavorite,
            isDiaryEditMode = state.mealRecordId != null,
            canPlanDiaryEntry = state.mealRecordId != null && state.recipeId != null,
            description = state.description,
            instructions = state.instructions,
            cookingSteps = steps,
            tags = PopularityFormatter.labels(
                state.visibility,
                state.originalRecipe?.likesCount ?: 0,
                state.originalRecipe?.copiesCount ?: 0,
            ) + tags,
            nutritionWarning = NutritionWarningFormatter.full(draft.nutrition),
            tagOptions = if (state.isEditable) TagFormatter.options(state.dietTags) else emptyList(),
            tagEditor = if (state.isEditable) {
                TagFormatter.editor(state.extraTags, state.tagInput, portionNutrition, state.cookingTimeMinutes)
            } else {
                null
            },
            foreignAuthorId = state.authorId?.takeIf {
                state.authorType != RecipeAuthorType.SYSTEM && it.raw.isNotBlank() && it != state.currentUserId
            },
            share = state.title.takeIf { it.isNotBlank() && state.content is RecipeDetailState.Content.Ready }?.let {
                DishShareFormatter.recipe(
                    title = it,
                    description = state.description,
                    steps = steps,
                    servings = state.servingsCount,
                    components = draft.ingredients.map { ing -> DishShareFormatter.Component(ing.name, ing.weightGrams) },
                    nutritionPer100g = draft.nutrition,
                    totalWeightGrams = totalWeight,
                    link = state.recipeId?.let { id -> CardLink.OfRecipe(id) },
                    isLinkPrivate = state.visibility.isHiddenFromOthers,
                    costLabel = draft.estimatedCost.takeIf { cost -> cost.amountMinor > 0L }
                        ?.let { cost -> MoneyFormatter.format(cost) },
                )
            },
            photo = state.imageId?.let { PhotoRef(PhotoKind.RECIPE, it) },
            ownershipNotice = ownershipNotice(state),
            canMakeOwnCopy = !state.isEditable && state.originalRecipe != null &&
                !state.isOwnedByCurrentUser && state.ownCopyId == null && state.mealRecordId == null,
            hasOwnCopy = state.ownCopyId != null && (!state.isOwnedByCurrentUser || state.isOwnPublication),
            // Чужой рецепт публиковать нечего; свою публикацию можно снять.
            canPublish = !state.isCopiedOnChange || state.isOwnPublication,
            // Свой рецепт можно снабдить фото из любого просмотра, новый — ещё до сохранения.
            // Фото чужого рецепта из дневника, планов и избранного достаётся его копии.
            photoTarget = when {
                state.recipeId == null ->
                    PhotoTarget.OfRecipe(RecipeId(DRAFT_CARD_ID))
                        .takeIf { state.isEditable && state.mealRecordId == null }
                state.isCopiedOnChange || state.isOwnPublication -> state.copyId?.let { PhotoTarget.OfRecipe(it) }
                state.isOwnedByCurrentUser -> PhotoTarget.OfRecipe(state.recipeId)
                else -> null
            },
            isPhotoAvailableAfterSave = false,
            selectedMealType = state.targetMealType,
            initialDateEpochMs = state.dateEpochMs,
            cookingTimeMinutes = state.cookingTimeMinutes,
            cookingTimeLabel = if (state.cookingTimeMinutes > 0) "${state.cookingTimeMinutes} мин" else "Не указано",
            servingsCount = state.servingsCount,
            servingsLabel = formatServingsLabel(state.servingsCount),
            basePortionGrams = basePortionGrams,
            portionMultiplierLabel = multiplierLabel,
            portionSummaryLabel = "$multiplierLabel × ${NutritionFormatter.formatGram(state.portionGrams)}",
            totalWeightLabel = NutritionFormatter.formatGram(totalWeight),
            totalCostLabel = draft.estimatedCost.takeIf { it.amountMinor > 0L }?.let { MoneyFormatter.format(it) },
            portionGrams = state.portionGrams,
            portionWeightLabel = NutritionFormatter.formatGram(state.portionGrams),
            portionCaloriesLabel = NutritionFormatter.formatCalories(portionNutrition.calories),
            portionProteinsLabel = NutritionFormatter.formatGram(portionNutrition.proteins),
            portionFatsLabel = NutritionFormatter.formatGram(portionNutrition.fats),
            portionCarbsLabel = NutritionFormatter.formatGram(portionNutrition.carbs),
            portionCostLabel = formattedPortionCost,
            portionUnitPriceLabel = RecipeNutritionCalculator.calculatePortionCost(
                totalCost = draft.estimatedCost,
                totalWeightGrams = totalWeight,
                portionWeightGrams = 100.0,
            )?.let { "${MoneyFormatter.format(it)} / 100 г" },
            dailyShareLabel = "${NutritionFormatter.formatPercentage(shareRatio)} от суточной нормы",
            nutritionMatrix = matrix,
            manualNutritionOverride = state.manualNutritionOverride,
            caloriesPer100gInput = state.caloriesPer100gInput,
            proteinsPer100gInput = state.proteinsPer100gInput,
            fatsPer100gInput = state.fatsPer100gInput,
            carbsPer100gInput = state.carbsPer100gInput,
            per100gSummaryLabel = "${draft.nutrition.calories.roundToInt()} ккал / 100 г",
            ingredients = ingredientUiModels,
            ingredientsCountLabel = formatIngredientCount(ingredientUiModels.size) + if (isScaled) " · на вашу порцию" else "",
            content = uiContent,
        )
    }

    private fun ownershipNotice(state: RecipeDetailState): String? = when {
        state.content !is RecipeDetailState.Content.Ready || state.recipeId == null -> null
        state.ownCopyId != null && !state.isOwnedByCurrentUser -> "Есть ваша версия этого рецепта"
        state.ownCopyId != null && state.isOwnPublication -> "Рецепт опубликован. Есть ваша изменённая копия"
        state.isOwnPublication && state.isEditable ->
            "Рецепт опубликован: изменения сохранятся в вашу копию, публикация не изменится"
        state.isCopiedOnChange ->
            "Рецепт не ваш: при первом изменении сохранится ваша копия, оригинал не изменится"
        else -> null
    }

    private fun formatIngredientCount(count: Int): String = when {
        count % 10 == 1 && count % 100 != 11 -> "$count компонент"
        count % 10 in 2..4 && count % 100 !in 12..14 -> "$count компонента"
        else -> "$count компонентов"
    }

    private fun formatServingsLabel(count: Int): String = when {
        count % 10 == 1 && count % 100 != 11 -> "$count порция"
        count % 10 in 2..4 && count % 100 !in 12..14 -> "$count порции"
        else -> "$count порций"
    }
}
