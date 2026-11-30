package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId

import dev.andre.nutritionist.domain.usecase.MealPlanPlacement

sealed interface ProductDetailCommand {
    data class Load(
        val productId: ProductId?,
        val mealRecordId: MealRecordId?,
        /** Карточка из дневника, планов или избранного: она должна открываться и без связи. */
        val isMine: Boolean = false,
    ) : ProductDetailCommand

    data class ToggleFavorite(val product: Product) : ProductDetailCommand

    data object LoadPlans : ProductDetailCommand

    data class Save(
        val existingProductId: ProductId?,
        val isOwnedByUser: Boolean,
        val product: Product,
        val priceRubles: Double?,
        val priceUnit: String,
        val portionGrams: Double,
        val mealRecordId: MealRecordId?,
        val originalMealRecord: MealRecord?,
        val isFavorite: Boolean,
        val placement: MealPlanPlacement? = null,
        val persistDraft: Boolean = true,
        /** Сохраняется копия этой чужой карточки. */
        val copiedFrom: ProductId? = null,
    ) : ProductDetailCommand

    data class Unpublish(val productId: ProductId) : ProductDetailCommand

    data class Publish(
        val existingProductId: ProductId?,
        val isOwnedByUser: Boolean,
        val product: Product,
        val priceRubles: Double?,
        val priceUnit: String,
        val isFavorite: Boolean,
    ) : ProductDetailCommand

    /** @param product копия с новым идентификатором и ссылкой на оригинал. */
    data class CloneToMine(val product: Product, val originId: ProductId) : ProductDetailCommand

    data class AddToDiary(
        val product: Product,
        val portionGrams: Double,
        val priceRubles: Double?,
        val priceUnit: String,
        val mealType: MealType,
        val dateEpochMs: Long,
        val additionalDatesEpochMs: List<Long> = emptyList(),
    ) : ProductDetailCommand
}
