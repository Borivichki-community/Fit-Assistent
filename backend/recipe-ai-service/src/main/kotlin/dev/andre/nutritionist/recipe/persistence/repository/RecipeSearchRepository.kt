package dev.andre.nutritionist.recipe.persistence.repository

import dev.andre.nutritionist.recipe.persistence.entity.RecipeEntity
import dev.andre.nutritionist.recipe.persistence.entity.RecipeIngredientEntity
import jakarta.persistence.EntityManager
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.Expression
import jakarta.persistence.criteria.Path
import jakarta.persistence.criteria.Predicate
import jakarta.persistence.criteria.Root
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.util.UUID

enum class RecipeSourceFilter { ALL, SYSTEM, MINE, COMMUNITY }

data class RecipeSearchCriteria(
    val query: String? = null,
    val authorType: String? = null,
    val visibility: String? = null,
    val currentUserId: String? = null,
    val allowedRecipeIds: Set<UUID> = emptySet(),
    val pageSize: Int = 20,
    val pageToken: String? = null,
    val source: RecipeSourceFilter = RecipeSourceFilter.ALL,
    val minCalories: BigDecimal? = null,
    val maxCalories: BigDecimal? = null,
    val minProteins: BigDecimal? = null,
    val maxProteins: BigDecimal? = null,
    val minFats: BigDecimal? = null,
    val maxFats: BigDecimal? = null,
    val minCarbs: BigDecimal? = null,
    val maxCarbs: BigDecimal? = null,
    val authorId: String? = null,
    val tags: Set<String> = emptySet(),
    /** Авторы из чёрного списка вызывающего. */
    val excludedAuthorIds: Set<String> = emptySet(),
)

interface RecipeSearchRepository {
    fun searchRecipes(criteria: RecipeSearchCriteria): KeysetSearchResult<RecipeEntity>
}

@Repository
class RecipeSearchRepositoryImpl(
    private val entityManager: EntityManager,
) : RecipeSearchRepository {
    override fun searchRecipes(criteria: RecipeSearchCriteria): KeysetSearchResult<RecipeEntity> {
        val cb: CriteriaBuilder = entityManager.criteriaBuilder
        val cq = cb.createQuery(RecipeEntity::class.java)
        val root: Root<RecipeEntity> = cq.from(RecipeEntity::class.java)

        val predicates = mutableListOf<Predicate>()

        val author = root.get<String>("authorId")
        val system = cb.equal(root.get<String>("authorType"), "SYSTEM")
        val rank = cb.selectCase<Int>().`when`(system, 0).otherwise(1)
        val publicVisibility = cb.equal(root.get<String>("visibility"), "PUBLIC")
        val access = mutableListOf(publicVisibility)
        criteria.currentUserId?.let { access.add(cb.equal(author, it)) }
        if (criteria.allowedRecipeIds.isNotEmpty()) access.add(root.get<UUID>("id").`in`(criteria.allowedRecipeIds))
        predicates.add(cb.or(*access.toTypedArray()))
        // Рецепт без состава не открыть и не посчитать: в каталоге его нет, чей бы он ни был.
        predicates.add(cb.isNotEmpty(root.get<MutableList<RecipeIngredientEntity>>("ingredients")))
        criteria.visibility?.takeIf { it.isNotBlank() }?.let {
            predicates.add(cb.equal(root.get<String>("visibility"), it))
        }
        criteria.authorId?.takeIf { it.isNotBlank() }?.let { predicates.add(cb.equal(author, it)) }
        if (criteria.excludedAuthorIds.isNotEmpty()) {
            predicates.add(cb.or(cb.isNull(author), cb.not(author.`in`(criteria.excludedAuthorIds))))
        }
        when (criteria.source) {
            RecipeSourceFilter.ALL -> {
                Unit
            }

            RecipeSourceFilter.SYSTEM -> {
                predicates.add(system)
            }

            RecipeSourceFilter.MINE -> {
                predicates.add(criteria.currentUserId?.let { cb.equal(author, it) } ?: cb.disjunction())
            }

            RecipeSourceFilter.COMMUNITY -> {
                predicates.add(cb.and(cb.not(system), publicVisibility))
                criteria.currentUserId?.let { predicates.add(cb.or(cb.isNull(author), cb.notEqual(author, it))) }
            }
        }

        criteria.minCalories?.let { predicates.add(cb.greaterThanOrEqualTo(root.get("caloriesPer100g"), it)) }
        criteria.maxCalories?.let { predicates.add(cb.lessThanOrEqualTo(root.get("caloriesPer100g"), it)) }
        criteria.minProteins?.let { predicates.add(cb.greaterThanOrEqualTo(root.get("proteinsPer100g"), it)) }
        criteria.maxProteins?.let { predicates.add(cb.lessThanOrEqualTo(root.get("proteinsPer100g"), it)) }
        criteria.minFats?.let { predicates.add(cb.greaterThanOrEqualTo(root.get("fatsPer100g"), it)) }
        criteria.maxFats?.let { predicates.add(cb.lessThanOrEqualTo(root.get("fatsPer100g"), it)) }
        criteria.minCarbs?.let { predicates.add(cb.greaterThanOrEqualTo(root.get("carbsPer100g"), it)) }
        criteria.maxCarbs?.let { predicates.add(cb.lessThanOrEqualTo(root.get("carbsPer100g"), it)) }

        criteria.authorType?.trim()?.takeIf { it.isNotEmpty() }?.let { type ->
            predicates.add(cb.equal(root.get<String>("authorType"), type))
        }

        criteria.query?.trim()?.takeIf { it.isNotEmpty() }?.let { q ->
            val pattern = "%${q.lowercase()}%"
            predicates.add(cb.like(cb.lower(root.get("title")), pattern))
        }

        criteria.tags.forEach { tag ->
            predicates.add(cb.isMember(tag, root.get<MutableSet<String>>("tags")))
        }

        // Копия весит вдвое больше отметки «нравится»: ею пользуются.
        val popularity: Expression<Int> =
            cb.sum(root.get<Int>("likesCount"), cb.prod(root.get<Int>("copiesCount"), 2))

        val cursor = KeysetCursor.fromPageToken(criteria.pageToken)
        if (cursor != null) {
            val idPath: Path<UUID> = root.get("id")
            val cursorRank = if (cursor.sortValue.startsWith("rank1:")) 1 else 0
            val position = PopularityCursor.parse(cursor.sortValue.removePrefix("rank0:").removePrefix("rank1:"))
            val cursorSort = position.title
            val colPath: Path<String> = root.get("title")
            val keysetPredicate =
                cb.or(
                    cb.greaterThan(colPath, cursorSort),
                    cb.and(
                        cb.equal(colPath, cursorSort),
                        cb.greaterThan(idPath, cursor.lastId),
                    ),
                )
            val withinRank =
                cb.or(
                    cb.lessThan(popularity, position.popularity),
                    cb.and(cb.equal(popularity, position.popularity), keysetPredicate),
                )
            predicates.add(cb.or(cb.greaterThan(rank, cursorRank), cb.and(cb.equal(rank, cursorRank), withinRank)))
        }

        cq.where(*predicates.toTypedArray())
        cq.orderBy(
            cb.asc(rank),
            cb.desc(popularity),
            cb.asc(root.get<String>("title")),
            cb.asc(root.get<UUID>("id")),
        )

        val boundedPageSize = criteria.pageSize.coerceIn(1, 100)
        val query = entityManager.createQuery(cq)
        query.maxResults = boundedPageSize + 1

        val resultList = query.resultList
        val hasMore = resultList.size > boundedPageSize
        val pageItems = if (hasMore) resultList.subList(0, boundedPageSize) else resultList

        val nextToken =
            if (hasMore && pageItems.isNotEmpty()) {
                val lastItem = pageItems.last()
                KeysetCursor(
                    sortValue =
                        "rank${if (lastItem.authorType == "SYSTEM") 0 else 1}:" +
                            PopularityCursor(lastItem.likesCount + 2 * lastItem.copiesCount, lastItem.title).encode(),
                    lastId = lastItem.id,
                ).toPageToken()
            } else {
                ""
            }

        return KeysetSearchResult(
            items = pageItems,
            nextPageToken = nextToken,
            totalCount = pageItems.size.toLong(),
        )
    }
}
