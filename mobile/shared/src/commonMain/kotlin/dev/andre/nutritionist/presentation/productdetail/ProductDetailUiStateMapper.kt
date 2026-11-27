package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.calculator.NutritionCalculator
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.presentation.formatters.MoneyFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter
import kotlin.math.roundToLong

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

        val shareRatio = if (state.dailyTargetCalories > 0) {
            portion.calories / state.dailyTargetCalories.toDouble()
        } else {
            0.0
        }

        val parsedPrice = ProductDetailUpdate.parseDecimal(state.priceInput)
        val portionPrice = if (parsedPrice != null && parsedPrice > 0.0) {
            val minor = (parsedPrice * (state.portionGrams / 100.0) * 100.0).roundToLong().coerceAtLeast(0L)
            MoneyFormatter.format(Money.fromMinor(minor))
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

        return ProductDetailUiState(
            title = title,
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
            portionWeightLabel = NutritionFormatter.formatGram(state.portionGrams),
            portionGrams = state.portionGrams,
            portionCaloriesLabel = NutritionFormatter.formatCalories(portion.calories),
            portionProteinsLabel = NutritionFormatter.formatGram(portion.proteins),
            portionFatsLabel = NutritionFormatter.formatGram(portion.fats),
            portionCarbsLabel = NutritionFormatter.formatGram(portion.carbs),
            portionPriceLabel = portionPrice,
            dailyShareLabel = "${NutritionFormatter.formatPercentage(shareRatio)} от суточной нормы",
            per100gSummaryLabel = "${cal100.toInt()} ккал / 100 г",
            selectedMealType = state.targetMealType ?: MealType.LUNCH,
            isDiaryEditMode = state.mealRecordId != null,
            content = uiContent,
        )
    }
}
