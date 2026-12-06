package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.domain.model.CatalogProduct
import dev.andre.nutritionist.recipe.domain.model.ProductId

data class CatalogCandidate(
    val product: CatalogProduct,
    val category: String,
)

/**
 * Отбирает из каталога продукты для модели: сначала названные пользователем, затем упомянутые
 * в пожелании, дальше по очереди из каждой категории. Исключённое в пожелании («без молока»)
 * и то, что в 100 г дороже всего бюджета, не попадает вовсе.
 */
object ProductPreselector {
    const val LIMIT = 60

    fun select(
        candidates: List<CatalogCandidate>,
        preferred: Set<ProductId>,
        userNote: String,
        maxBudgetMinor: Long,
        limit: Int = LIMIT,
    ): List<CatalogProduct> {
        val note = NoteKeywords.parse(userNote)
        val allowed =
            candidates.filter {
                it.product.id in preferred ||
                    (!note.excludes(it) && it.product.pricePer100gMinor <= maxBudgetMinor)
            }
        val (named, rest) = allowed.partition { it.product.id in preferred }
        // Пожелание не должно вытеснить всё остальное: ему отдаётся не больше половины списка.
        val mentioned = rest.filter(note::mentions).sortedWith(byValue).take(limit / 2)
        val rotation =
            (rest - mentioned.toSet())
                .groupBy { it.category }
                .toSortedMap()
                .values
                .map { it.sortedWith(byValue) }
        return (named + mentioned + interleave(rotation))
            .map { it.product }
            .take(limit)
    }

    private val byValue: Comparator<CatalogCandidate> =
        compareByDescending<CatalogCandidate> {
            it.product.proteinsPer100g / it.product.pricePer100gMinor.coerceAtLeast(1L)
        }.thenBy { it.product.name }

    private fun interleave(groups: Collection<List<CatalogCandidate>>): List<CatalogCandidate> {
        val longest = groups.maxOfOrNull { it.size } ?: return emptyList()
        return (0 until longest).flatMap { index -> groups.mapNotNull { it.getOrNull(index) } }
    }
}
