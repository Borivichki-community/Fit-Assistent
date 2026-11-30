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

/** Слова пожелания, по которым ищут продукты; «без», «не» и «кроме» превращают следующее слово в запрет. */
internal class NoteKeywords private constructor(
    private val wanted: Set<String>,
    private val unwanted: Set<String>,
) {
    fun mentions(candidate: CatalogCandidate): Boolean = wanted.any { matches(candidate, it) }

    fun excludes(candidate: CatalogCandidate): Boolean = unwanted.any { matches(candidate, it) }

    private fun matches(
        candidate: CatalogCandidate,
        stem: String,
    ): Boolean =
        normalize(candidate.product.name).contains(stem) ||
            categoryStems[candidate.category.uppercase()].orEmpty().any { stem.startsWith(it) || it.startsWith(stem) }

    companion object {
        private const val MIN_WORD = 3
        private const val MIN_STEM = 3
        private val negations = setOf("без", "не", "кроме", "исключи", "исключить")
        private val ignored =
            setOf(
                "блюд",
                "блюдо",
                "блюда",
                "больше",
                "меньше",
                "простые",
                "хочу",
                "чтобы",
                "можно",
                "меню",
                "день",
                "вариант",
                "подбери",
                "другой",
                "состав",
                "сделай",
                "его",
                "разнообразным",
                "для",
                "или",
                "при",
                "минут",
                "продуктов",
                "продукты",
            )
        private val categoryStems =
            mapOf(
                "VEGETABLE" to listOf("овощ"),
                "FRUIT" to listOf("фрукт"),
                "MEAT" to listOf("мяс"),
                "POULTRY" to listOf("птиц"),
                "FISH" to listOf("рыб", "морепродукт"),
                "DAIRY" to listOf("молоч", "лактоз"),
                "GRAIN" to listOf("круп", "каш", "злак"),
            )

        fun parse(note: String): NoteKeywords {
            val wanted = mutableSetOf<String>()
            val unwanted = mutableSetOf<String>()
            // mutable by design: a negation applies to the word that follows it.
            var isNegated = false
            for (word in normalize(note).split(Regex("[^а-яa-z]+")).filter(String::isNotBlank)) {
                if (word in negations) {
                    isNegated = true
                    continue
                }
                if (word.length >= MIN_WORD && word !in ignored) {
                    // Окончание отбрасывается: «курицу» и «курица» — одно и то же.
                    val stem = word.take(maxOf(MIN_STEM, word.length - 2))
                    if (isNegated) unwanted.add(stem) else wanted.add(stem)
                }
                isNegated = false
            }
            return NoteKeywords(wanted, unwanted)
        }

        private fun normalize(text: String): String = text.lowercase().replace('ё', 'е')
    }
}
