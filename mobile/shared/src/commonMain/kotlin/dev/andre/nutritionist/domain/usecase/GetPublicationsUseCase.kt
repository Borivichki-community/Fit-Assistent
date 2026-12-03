package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeSearchCriteria
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first

/** Открытые для всех материалы одного автора. */
data class Publications(
    val recipes: List<Recipe>,
    val products: List<Product>,
)

class GetPublicationsUseCase(
    private val recipeCatalogRepository: RecipeCatalogRepository,
    private val catalogRepository: CatalogRepository,
    private val dispatchers: CoroutineDispatchers,
) {
    suspend operator fun invoke(authorId: UserId): Result<Publications> = withContext(dispatchers.io) {
        runCatching {
            coroutineScope {
                val recipes = async { recipes(authorId) }
                val products = async { products(authorId) }
                Publications(recipes.await(), products.await())
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    /** Публикации, копии которых есть на устройстве: свои рецепты и сохранённые продукты. */
    suspend fun saved(authorId: UserId): Publications = Publications(
        recipes = recipeCatalogRepository.observeMyRecipes().first()
            .filter { it.authorId == authorId && it.visibility == ContentVisibility.PUBLIC },
        products = catalogRepository.observeFavoriteProducts().first()
            .filter { it.authorId == authorId && it.visibility == ContentVisibility.PUBLIC },
    )

    private suspend fun recipes(authorId: UserId): List<Recipe> = pages { token ->
        val page = recipeCatalogRepository.searchPublicRecipes(
            RecipeSearchCriteria(
                authorId = authorId,
                visibility = ContentVisibility.PUBLIC,
                pageSize = PAGE_SIZE,
                pageToken = token,
            ),
        ).getOrThrow()
        page.items to page.nextPageToken
    }.filter { it.authorId == authorId && it.visibility == ContentVisibility.PUBLIC }
        .distinctBy { it.id }

    // Каталог продуктов не фильтрует по видимости, поэтому свои черновики отсекаются здесь.
    private suspend fun products(authorId: UserId): List<Product> = pages { token ->
        val (items, next) = catalogRepository.searchProducts(
            authorId = authorId,
            pageSize = PAGE_SIZE,
            pageToken = token.orEmpty(),
        ).getOrThrow()
        items to next
    }.filter { it.authorId == authorId && it.visibility == ContentVisibility.PUBLIC }
        .distinctBy { it.id }

    private suspend fun <T> pages(load: suspend (String?) -> Pair<List<T>, String?>): List<T> {
        val result = mutableListOf<T>()
        val seen = mutableSetOf<String>()
        // mutable by design: pages are fetched one after another using the cursor.
        var token: String? = null
        do {
            val (items, next) = load(token)
            result.addAll(items)
            token = next?.takeIf { it.isNotBlank() && seen.add(it) }
        } while (token != null && seen.size < MAX_PAGES)
        return result.toList()
    }

    private companion object {
        const val PAGE_SIZE = 50
        const val MAX_PAGES = 10
    }
}
