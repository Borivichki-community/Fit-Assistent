package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.repository.CardMarkKind
import dev.andre.nutritionist.domain.repository.CardMarkRepository
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

/**
 * Копирует открытую публикацию автора в личные материалы и «Избранное».
 * Закрытый профиль запрещает копирование; для рецептов это проверяет и сервер.
 */
class CopyFromAuthorUseCase(
    private val socialRepository: SocialRepository,
    private val recipeCatalogRepository: RecipeCatalogRepository,
    private val recipeRepository: RecipeRepository,
    private val catalogRepository: CatalogRepository,
    private val dispatchers: CoroutineDispatchers,
    private val cardMarks: CardMarkRepository? = null,
) {
    suspend fun recipe(authorId: UserId, recipe: Recipe): Result<Unit> = copy(authorId) {
        val forked = recipeCatalogRepository.forkRecipe(recipe.id, recipe.title).getOrThrow()
        recipeRepository.saveRecipe(forked).getOrThrow()
    }

    suspend fun product(authorId: UserId, product: Product, regionId: RegionId?): Result<Unit> = copy(authorId) {
        val price = (product.prices.firstOrNull { it.regionId == regionId } ?: product.prices.firstOrNull())?.price
        val created = catalogRepository.createProduct(
            // Штрихкод принадлежит оригиналу и в личную копию не переносится.
            product = product.copy(
                id = ProductId(""),
                barcode = null,
                visibility = ContentVisibility.PRIVATE,
                isVerified = false,
            ),
            priceRubles = price?.amount?.let { it.amountMinor / 100.0 },
            unit = price?.unit ?: "100G",
            regionId = regionId,
        ).getOrThrow()
        catalogRepository.saveFavoriteProductSnapshot(created).getOrThrow()
        cardMarks?.mark(CardLink.OfProduct(product.id), CardMarkKind.COPY, active = true)
    }

    private suspend fun copy(authorId: UserId, block: suspend () -> Unit): Result<Unit> =
        withContext(dispatchers.io) {
            runCatching {
                val author = socialRepository.getPublicProfiles(listOf(authorId)).getOrThrow()
                    .firstOrNull { it.userId == authorId }
                if (author?.isOpen == false) throw DomainError.Forbidden("Author profile is closed")
                block()
            }.onFailure { if (it is CancellationException) throw it }
        }
}
