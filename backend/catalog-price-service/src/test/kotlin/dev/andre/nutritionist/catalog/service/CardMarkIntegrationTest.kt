package dev.andre.nutritionist.catalog.service

import dev.andre.nutritionist.catalog.AbstractPostgresIntegrationTest
import dev.andre.nutritionist.catalog.persistence.entity.ProductEntity
import dev.andre.nutritionist.catalog.persistence.repository.ProductJpaRepository
import dev.andre.nutritionist.catalog.persistence.repository.ProductSearchCriteria
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.math.BigDecimal
import java.util.UUID

class CardMarkIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var marks: CardMarkService

    @Autowired
    private lateinit var catalog: CatalogService

    @Autowired
    private lateinit var products: ProductJpaRepository

    private fun product(name: String): ProductEntity =
        products.save(
            ProductEntity(
                name = name,
                caloriesPer100g = BigDecimal("100.00"),
                proteinsPer100g = BigDecimal("10.00"),
                fatsPer100g = BigDecimal("5.00"),
                carbsPer100g = BigDecimal("10.00"),
                authorId = "author-marks",
            ),
        )

    @Test
    fun `popular products come first on every page and saving keeps the counters`() {
        val marker = "Rank${UUID.randomUUID().toString().take(8)}"
        val plain = product("$marker A")
        val liked = product("$marker B")
        val copied = product("$marker C")
        marks.setMark(liked.id, "reader", CardMark.LIKE, active = true)
        marks.setMark(liked.id, "reader", CardMark.LIKE, active = true)
        val counts = marks.setMark(copied.id, "reader", CardMark.COPY, active = true)
        assertEquals(CardMarkCounts(likes = 0, copies = 1), counts)

        catalog.publishUserProduct(copied.id, "author-marks", isAdmin = true, visibility = "PUBLIC")

        val found = mutableListOf<Pair<UUID, Int>>()
        var token: String? = null
        do {
            val page = catalog.searchProducts(ProductSearchCriteria(query = marker, pageSize = 1, pageToken = token))
            found += page.items.map { it.id to it.likesCount + it.copiesCount }
            token = page.nextPageToken.takeIf { it.isNotEmpty() }
        } while (token != null)

        assertEquals(listOf(copied.id to 1, liked.id to 1, plain.id to 0), found)
    }
}
