package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.calculator.NutritionCalculator
import dev.andre.nutritionist.domain.calculator.ProductPriceCalculator
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.isHiddenFromOthers
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.presentation.formatters.MoneyFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter
import dev.andre.nutritionist.presentation.formatters.PopularityFormatter
import dev.andre.nutritionist.presentation.formatters.TagFormatter
import dev.andre.nutritionist.presentation.mappers.DetailNutritionMatrixMapper
import dev.andre.nutritionist.presentation.formatters.DishShareFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionWarningFormatter
import dev.andre.nutritionist.domain.model.DRAFT_CARD_ID
import dev.andre.nutritionist.domain.model.ProductId

class ProductDetailUiStateMapper : UiStateMapper<ProductDetailState, ProductDetailUiState> {

    override fun map(state: ProductDetailState): ProductDetailUiState {
        val cal100 = ProductDetailUpdate.parseDecimal(state.caloriesInput) ?: 0.0
        val prot100 = ProductDetailUpdate.parseDecimal(state.proteinsInput) ?: 0.0
        val fat100 = ProductDetailUpdate.parseDecimal(state.fatsInput) ?: 0.0
        val carb100 = ProductDetailUpdate.parseDecimal(state.carbsInput) ?: 0.0
        val per100g = NutritionFacts(
            calories = cal100.coerceAtLeast(0.0),
            proteins = prot100.coerceAtLeast(0.0),
            fats = fat100.coerceAtLeast(0.0),
            carbs = carb100.coerceAtLeast(0.0),
        )
        val portion = NutritionCalculator.calculatePortion(per100g, state.portionGrams)
        val effectiveGoal = state.dailyGoal?.takeIf { it.targetCalories > 0 }
            ?: DetailNutritionMatrixMapper.defaultGoalForCalories(state.dailyTargetCalories)
        val matrix = DetailNutritionMatrixMapper.build(portion = per100g, goal = effectiveGoal)

        val shareRatio = if (effectiveGoal.targetCalories > 0) {
            portion.calories / effectiveGoal.targetCalories.toDouble()
        } else {
            0.0
        }

        val piece = state.pieceWeightGrams
        val pieces = piece?.takeIf { state.isPortionInPieces }?.let { state.portionGrams / it }
        val parsedPrice = ProductDetailUpdate.parseDecimal(state.priceInput)
        val portionPrice = if (parsedPrice != null && parsedPrice > 0.0) {
            val money = ProductPriceCalculator.calculatePortionCostFromRubles(
                priceRubles = parsedPrice,
                unit = state.priceUnit,
                weightGrams = state.portionGrams,
            )
            MoneyFormatter.format(money)
        } else {
            null
        }

        val uiContent = when (val c = state.content) {
            ProductDetailState.Content.Loading -> ProductDetailUiState.Content.Loading
            is ProductDetailState.Content.Ready -> ProductDetailUiState.Content.Ready(
                isSaving = c.isSaving,
                isPublishing = c.isPublishing,
                isLoggingToDiary = c.isLoggingToDiary,
            )
            is ProductDetailState.Content.Error -> ProductDetailUiState.Content.Error(c.message)
        }

        val title = when {
            state.productId == null && state.mealRecordId == null -> "Новый продукт"
            state.name.isNotBlank() -> state.name
            else -> "Продукт"
        }

        val overline = buildString {
            append(state.category.ifBlank { "ПРОДУКТ" }.uppercase())
            append(" · ИНГРЕДИЕНТ")
        }

        val tags = TagFormatter.labels(state.dietTags, per100g, extra = state.extraTags)

        return ProductDetailUiState(
            planPicker = state.planPicker,
            title = title,
            categoryOverline = overline,
            isCreateMode = state.productId == null && state.mealRecordId == null,
            isEditable = state.isEditable,
            isOwnedByCurrentUser = state.isOwnedByCurrentUser,
            visibility = state.visibility,
            isPublic = state.visibility == ContentVisibility.PUBLIC,
            isVerified = state.isVerified,
            isFavorite = state.isFavorite,
            name = state.name,
            category = state.category,
            barcode = state.barcode,
            description = state.description,
            manufacturer = state.manufacturer,
            country = state.country,
            shelfLife = state.shelfLife,
            storageConditions = state.storageConditions,
            caloriesInput = state.caloriesInput,
            proteinsInput = state.proteinsInput,
            fatsInput = state.fatsInput,
            carbsInput = state.carbsInput,
            priceInput = state.priceInput,
            portionWeightLabel = if (pieces != null) {
                "${NutritionFormatter.formatPieces(pieces)} · ${NutritionFormatter.formatGram(state.portionGrams)}"
            } else {
                NutritionFormatter.formatGram(state.portionGrams)
            },
            canCountPieces = piece != null,
            isPortionInPieces = pieces != null,
            portionAmountInput = state.portionAmountInput
                ?: NutritionFormatter.formatMacroValue(pieces ?: state.portionGrams).filter { it.isDigit() || it == ',' },
            pieceHint = piece?.let { "1 шт = ${NutritionFormatter.formatGram(it)}" },
            pieceWeightInput = state.pieceWeightInput,
            portionGrams = state.portionGrams,
            portionCaloriesLabel = NutritionFormatter.formatCalories(portion.calories),
            portionProteinsLabel = NutritionFormatter.formatGram(portion.proteins),
            portionFatsLabel = NutritionFormatter.formatGram(portion.fats),
            portionCarbsLabel = NutritionFormatter.formatGram(portion.carbs),
            portionPriceLabel = portionPrice,
            pricePer100gLabel = parsedPrice?.takeIf { it > 0.0 }?.let {
                MoneyFormatter.format(ProductPriceCalculator.calculatePortionCostFromRubles(it, state.priceUnit, 100.0))
            },
            dailyShareLabel = "${NutritionFormatter.formatPercentage(shareRatio)} от суточной нормы",
            per100gSummaryLabel = "${cal100.toInt()} ккал / 100 г",
            nutritionMatrix = matrix,
            tags = PopularityFormatter.labels(
                state.visibility,
                state.originalProduct?.likesCount ?: 0,
                state.originalProduct?.copiesCount ?: 0,
            ) + tags,
            nutritionWarning = NutritionWarningFormatter.full(per100g, state.category),
            tagOptions = if (state.isEditable) TagFormatter.options(state.dietTags) else emptyList(),
            tagEditor = if (state.isEditable) {
                TagFormatter.editor(state.extraTags, state.tagInput, per100g)
            } else {
                null
            },
            foreignAuthorId = state.authorId?.takeIf { it.raw.isNotBlank() && it != state.currentUserId },
            ownershipNotice = ownershipNotice(state),
            canMakeOwnCopy = !state.isEditable && state.originalProduct != null &&
                !state.isOwnedByCurrentUser && state.ownCopyId == null && state.mealRecordId == null,
            hasOwnCopy = state.ownCopyId != null && (!state.isOwnedByCurrentUser || state.isOwnPublication),
            // Чужую карточку публиковать нечего; свою публикацию можно снять.
            canPublish = !state.isCopiedOnChange || state.isOwnPublication,
            share = state.name.takeIf { it.isNotBlank() && state.content is ProductDetailState.Content.Ready }?.let {
                DishShareFormatter.product(
                    name = it,
                    category = state.category,
                    manufacturer = state.manufacturer,
                    link = state.productId?.let { id -> CardLink.OfProduct(id) },
                    isLinkPrivate = state.visibility.isHiddenFromOthers,
                    nutritionPer100g = per100g,
                    pricePer100gLabel = parsedPrice?.takeIf { price -> price > 0.0 }?.let { price ->
                        MoneyFormatter.format(
                            ProductPriceCalculator.calculatePortionCostFromRubles(price, state.priceUnit, 100.0),
                        )
                    },
                )
            },
            photo = state.imageId?.let { PhotoRef(PhotoKind.PRODUCT, it) },
            // Свою карточку можно снабдить фото из любого просмотра, новую — ещё до сохранения.
            // Фото чужой карточки из дневника, планов и избранного достаётся её копии.
            photoTarget = when {
                state.productId == null ->
                    PhotoTarget.OfProduct(ProductId(DRAFT_CARD_ID))
                        .takeIf { state.isEditable && state.mealRecordId == null }
                state.isCopiedOnChange || state.isOwnPublication -> state.copyId?.let { PhotoTarget.OfProduct(it) }
                state.isOwnedByCurrentUser -> PhotoTarget.OfProduct(state.productId)
                else -> null
            },
            isPhotoAvailableAfterSave = false,
            selectedMealType = state.targetMealType ?: MealType.LUNCH,
            initialDateEpochMs = state.dateEpochMs,
            isDiaryEditMode = state.mealRecordId != null,
            canPlanDiaryEntry = state.mealRecordId != null && state.productId != null,
            content = uiContent,
        )
    }

    private fun ownershipNotice(state: ProductDetailState): String? = when {
        state.content !is ProductDetailState.Content.Ready || state.productId == null -> null
        state.ownCopyId != null && !state.isOwnedByCurrentUser -> "Есть ваша версия этой карточки"
        state.ownCopyId != null && state.isOwnPublication -> "Карточка опубликована. Есть ваша изменённая копия"
        state.isOwnPublication && state.isEditable ->
            "Карточка опубликована: изменения сохранятся в вашу копию, публикация не изменится"
        state.isCopiedOnChange ->
            "Карточка не ваша: при первом изменении сохранится ваша копия, оригинал не изменится"
        else -> null
    }
}
