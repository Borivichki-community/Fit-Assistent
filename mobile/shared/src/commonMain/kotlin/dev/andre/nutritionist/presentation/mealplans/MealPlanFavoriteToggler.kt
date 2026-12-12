package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.PlanItemType
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeRepository

/** Переключает «Избранное» для продукта или рецепта, стоящего в плане. */
class MealPlanFavoriteToggler(
    private val recipeCatalogRepository: RecipeCatalogRepository,
    private val recipeRepository: RecipeRepository? = null,
    private val catalogRepository: CatalogRepository? = null,
) {

    suspend fun toggle(item: MealPlanItem): Result<Boolean> = when (item.itemType) {
        PlanItemType.PRODUCT -> toggleProduct(ProductId(item.itemId))
        PlanItemType.RECIPE -> toggleRecipe(RecipeId(item.itemId))
        PlanItemType.UNSPECIFIED, PlanItemType.EXERCISE -> unavailable()
    }

    private suspend fun toggleProduct(id: ProductId): Result<Boolean> {
        val repository = catalogRepository ?: return unavailable()
        val product = repository.getFavoriteProductById(id)
            ?: repository.getProduct(id).getOrElse { return Result.failure(it) }
        return repository.toggleFavoriteProduct(product)
    }

    private suspend fun toggleRecipe(id: RecipeId): Result<Boolean> {
        val repository = recipeRepository ?: return unavailable()
        val recipe = repository.getSavedRecipeById(id)
            ?: recipeCatalogRepository.getRecipeById(id).getOrElse { return Result.failure(it) }
        return repository.toggleFavoriteRecipe(recipe)
    }

    private fun unavailable(): Result<Boolean> =
        Result.failure(IllegalStateException("Избранное для этой позиции недоступно"))
}
