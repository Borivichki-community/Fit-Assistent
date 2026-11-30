package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.withProductReplaced
import dev.andre.nutritionist.domain.model.withRecipeReplaced
import dev.andre.nutritionist.domain.repository.CardMarkKind
import dev.andre.nutritionist.domain.repository.CardMarkRepository
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.MealPlanRepository
import dev.andre.nutritionist.domain.repository.RecipeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

/**
 * Копия занимает место оригинала в избранном и в своих планах и засчитывается оригиналу.
 * Прошлые записи дневника не меняются: история не переписывается.
 */
class ReplaceWithOwnCopyUseCase(
    private val catalogRepository: CatalogRepository,
    private val mealPlanRepository: MealPlanRepository,
    private val dispatchers: CoroutineDispatchers,
    private val cardMarks: CardMarkRepository? = null,
    private val recipeRepository: RecipeRepository? = null,
) {
    suspend operator fun invoke(originId: ProductId, copy: Product, userId: UserId): Result<Unit> =
        withContext(dispatchers.io) {
            runCatching {
                cardMarks?.mark(CardLink.OfProduct(originId), CardMarkKind.COPY, active = true)
                catalogRepository.replaceFavoriteWithCopy(originId, copy)
                updateOwnPlans(userId) { it.withProductReplaced(originId, copy) }
            }.onFailure { if (it is CancellationException) throw it }
        }

    /** Копию рецепта оригиналу засчитывает сервер, когда получает её со ссылкой на него. */
    suspend fun recipe(originId: RecipeId, copy: Recipe, userId: UserId): Result<Unit> =
        withContext(dispatchers.io) {
            runCatching {
                recipeRepository?.replaceSavedRecipeWithCopy(originId, copy)
                updateOwnPlans(userId) { it.withRecipeReplaced(originId, copy) }
            }.onFailure { if (it is CancellationException) throw it }
        }

    private suspend fun updateOwnPlans(userId: UserId, replace: (MealPlanTemplate) -> MealPlanTemplate?) {
        mealPlanRepository.getCachedMealPlans().getOrThrow()
            .filter { it.authorId == userId }
            .mapNotNull(replace)
            .forEach { mealPlanRepository.updateMealPlan(it).getOrThrow() }
    }
}
