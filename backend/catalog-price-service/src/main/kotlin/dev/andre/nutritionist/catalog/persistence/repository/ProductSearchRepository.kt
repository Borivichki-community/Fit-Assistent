package dev.andre.nutritionist.catalog.persistence.repository

import dev.andre.nutritionist.catalog.persistence.entity.ProductEntity
import jakarta.persistence.EntityManager
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.Expression
import jakarta.persistence.criteria.Path
import jakarta.persistence.criteria.Predicate
import jakarta.persistence.criteria.Root
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.util.UUID

interface ProductSearchRepository {
    fun searchProducts(criteria: ProductSearchCriteria): KeysetSearchResult<ProductEntity>
}

private val POPULARITY_PREFIX = Regex("^p(\\d+):")

@Repository
class ProductSearchRepositoryImpl(
    private val entityManager: EntityManager,
) : ProductSearchRepository {
    override fun searchProducts(criteria: ProductSearchCriteria): KeysetSearchResult<ProductEntity> {
        val cb: CriteriaBuilder = entityManager.criteriaBuilder
        val cq = cb.createQuery(ProductEntity::class.java)
        val root: Root<ProductEntity> = cq.from(ProductEntity::class.java)

        val predicates = mutableListOf<Predicate>()

        val author = root.get<String>("authorId")
        val system = cb.isNull(author)
        val rank = cb.selectCase<Int>().`when`(system, 0).otherwise(1)
        val publicVisibility = cb.equal(root.get<String>("visibility"), "PUBLIC")
        criteria.authorId?.takeIf { it.isNotBlank() }?.let { predicates.add(cb.equal(author, it)) }
        when (criteria.source) {
            CatalogSourceFilter.ALL -> {
                Unit
            }

            CatalogSourceFilter.SYSTEM -> {
                predicates.add(system)
            }

            CatalogSourceFilter.MINE -> {
                predicates.add(criteria.currentUserId?.let { cb.equal(author, it) } ?: cb.disjunction())
            }

            CatalogSourceFilter.COMMUNITY -> {
                predicates.add(cb.and(cb.isNotNull(author), publicVisibility))
                criteria.currentUserId?.let { predicates.add(cb.notEqual(author, it)) }
            }
        }

        if (!criteria.includeAllForAdmin) {
            val publicVisibility = cb.equal(root.get<String>("visibility"), "PUBLIC")
            val userId = criteria.currentUserId?.takeIf { it.isNotBlank() }
            if (userId != null) {
                predicates.add(cb.or(publicVisibility, cb.equal(root.get<String>("authorId"), userId)))
            } else {
                predicates.add(publicVisibility)
            }
        }

        criteria.query?.trim()?.takeIf { it.isNotEmpty() }?.let { q ->
            val pattern = "%${q.lowercase()}%"
            predicates.add(cb.like(cb.lower(root.get("name")), pattern))
        }

        criteria.category?.trim()?.takeIf { it.isNotEmpty() }?.let { cat ->
            predicates.add(cb.equal(cb.lower(root.get("category")), cat.lowercase()))
        }

        criteria.minCalories?.let {
            predicates.add(cb.greaterThanOrEqualTo(root.get("caloriesPer100g"), it))
        }
        criteria.maxCalories?.let {
            predicates.add(cb.lessThanOrEqualTo(root.get("caloriesPer100g"), it))
        }
        criteria.minProteins?.let {
            predicates.add(cb.greaterThanOrEqualTo(root.get("proteinsPer100g"), it))
        }
        criteria.maxProteins?.let {
            predicates.add(cb.lessThanOrEqualTo(root.get("proteinsPer100g"), it))
        }

        criteria.minFats?.let { predicates.add(cb.greaterThanOrEqualTo(root.get("fatsPer100g"), it)) }
        criteria.maxFats?.let { predicates.add(cb.lessThanOrEqualTo(root.get("fatsPer100g"), it)) }
        criteria.minCarbs?.let { predicates.add(cb.greaterThanOrEqualTo(root.get("carbsPer100g"), it)) }
        criteria.maxCarbs?.let { predicates.add(cb.lessThanOrEqualTo(root.get("carbsPer100g"), it)) }

        criteria.tags.forEach { tag ->
            predicates.add(cb.isMember(tag, root.get<MutableSet<String>>("tags")))
        }

        // Копия весит вдвое больше отметки «нравится»: ею пользуются.
        val popularity: Expression<Int> =
            cb.sum(root.get<Int>("likesCount"), cb.prod(root.get<Int>("copiesCount"), 2))

        val sortColName =
            when (criteria.sortBy.lowercase()) {
                "calories" -> "caloriesPer100g"
                "proteins" -> "proteinsPer100g"
                else -> "name"
            }

        val cursor = KeysetCursor.fromPageToken(criteria.pageToken)
        if (cursor != null) {
            val idPath: Path<UUID> = root.get("id")
            val cursorRank = if (cursor.sortValue.startsWith("rank1:")) 1 else 0
            val ranked = cursor.sortValue.removePrefix("rank0:").removePrefix("rank1:")
            val popularityPrefix = POPULARITY_PREFIX.find(ranked).takeIf { sortColName == "name" }
            val cursorPopularity = popularityPrefix?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val cursorSort = popularityPrefix?.let { ranked.removePrefix(it.value) } ?: ranked
            val keysetPredicate =
                when (sortColName) {
                    "caloriesPer100g", "proteinsPer100g" -> {
                        val sortValueNum = cursorSort.toBigDecimalOrNull() ?: BigDecimal.ZERO
                        val colPath: Path<BigDecimal> = root.get(sortColName)
                        cb.or(
                            cb.greaterThan(colPath, sortValueNum),
                            cb.and(
                                cb.equal(colPath, sortValueNum),
                                cb.greaterThan(idPath, cursor.lastId),
                            ),
                        )
                    }

                    else -> {
                        val colPath: Path<String> = root.get("name")
                        cb.or(
                            cb.greaterThan(colPath, cursorSort),
                            cb.and(
                                cb.equal(colPath, cursorSort),
                                cb.greaterThan(idPath, cursor.lastId),
                            ),
                        )
                    }
                }
            // При сортировке по названию сначала идут более популярные карточки.
            val withinRank =
                if (sortColName == "name") {
                    cb.or(
                        cb.lessThan(popularity, cursorPopularity),
                        cb.and(cb.equal(popularity, cursorPopularity), keysetPredicate),
                    )
                } else {
                    keysetPredicate
                }
            predicates.add(cb.or(cb.greaterThan(rank, cursorRank), cb.and(cb.equal(rank, cursorRank), withinRank)))
        }

        cq.where(*predicates.toTypedArray())

        cq.orderBy(
            listOfNotNull(
                cb.asc(rank),
                cb.desc(popularity).takeIf { sortColName == "name" },
                cb.asc(root.get<Any>(sortColName)),
                cb.asc(root.get<UUID>("id")),
            ),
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
                val sortValue =
                    when (sortColName) {
                        "caloriesPer100g" -> lastItem.caloriesPer100g.toPlainString()
                        "proteinsPer100g" -> lastItem.proteinsPer100g.toPlainString()
                        else -> "p${lastItem.likesCount + 2 * lastItem.copiesCount}:${lastItem.name}"
                    }
                val lastId = checkNotNull(lastItem.id) { "Product id cannot be null" }
                KeysetCursor(sortValue = "rank${if (lastItem.authorId == null) 0 else 1}:$sortValue", lastId = lastId).toPageToken()
            } else {
                ""
            }

        return KeysetSearchResult(
            items = pageItems,
            nextPageToken = nextToken,
            hasMore = hasMore,
        )
    }
}
