package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.ProductId

sealed interface ProductDetailNews {
    data object Leave : ProductDetailNews
    data class ShowSnackbar(val message: String) : ProductDetailNews
    data class DiaryEntryAdded(val record: MealRecord) : ProductDetailNews
    data object AddedToPlans : ProductDetailNews
    data class DiaryEntryUpdated(val record: MealRecord) : ProductDetailNews
    data class SavedAndUpdated(val productId: ProductId) : ProductDetailNews

    data class OpenProduct(val productId: ProductId) : ProductDetailNews
}
