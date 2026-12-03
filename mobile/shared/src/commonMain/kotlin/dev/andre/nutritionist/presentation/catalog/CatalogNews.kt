package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId

sealed interface CatalogNews {
    data class NavigateToProductDetail(
        val productId: ProductId,
        val isEditable: Boolean,
        val mealType: MealType? = null,
        val dateEpochMs: Long = 0L,
    ) : CatalogNews

    data class NavigateToRecipeDetail(
        val recipeId: RecipeId,
        val isEditable: Boolean,
        val mealType: MealType? = null,
        val dateEpochMs: Long = 0L,
    ) : CatalogNews

    data class NavigateToAuthor(val authorId: UserId) : CatalogNews
    data object NavigateToCreateRecipe : CatalogNews
    data object NavigateToCreateProduct : CatalogNews
    data class IngredientPicked(val product: Product) : CatalogNews
    data class ShowSnackbar(val message: String) : CatalogNews
}
