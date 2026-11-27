package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId

sealed interface CatalogNews {
    data class NavigateToProductDetail(
        val productId: ProductId,
        val isEditable: Boolean,
        val mealType: MealType? = null,
    ) : CatalogNews

    data class NavigateToRecipeDetail(
        val recipeId: RecipeId,
        val isEditable: Boolean,
        val mealType: MealType? = null,
    ) : CatalogNews

    data object NavigateToCreateRecipe : CatalogNews
    data object NavigateToCreateProduct : CatalogNews
    data class DiaryEntryAdded(val record: MealRecord) : CatalogNews
    data class IngredientPicked(val product: Product) : CatalogNews
    data class ShowSnackbar(val message: String) : CatalogNews
}
