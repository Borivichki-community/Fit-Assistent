package dev.andre.nutritionist.catalog.seed

import dev.andre.nutritionist.catalog.AbstractPostgresIntegrationTest
import dev.andre.nutritionist.catalog.grpc.mapper.toProto
import dev.andre.nutritionist.catalog.persistence.repository.ProductJpaRepository
import dev.andre.nutritionist.catalog.persistence.repository.RegionJpaRepository
import dev.andre.nutritionist.catalog.persistence.repository.RegionalPriceJpaRepository
import dev.andre.nutritionist.catalog.service.CatalogService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.math.BigDecimal
import java.util.UUID

private val MOSCOW_ID = UUID.fromString("10000000-0000-0000-0000-000000000001")

class CatalogSeedDataIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var productRepository: ProductJpaRepository

    @Autowired
    private lateinit var regionRepository: RegionJpaRepository

    @Autowired
    private lateinit var regionalPriceRepository: RegionalPriceJpaRepository

    @Autowired
    private lateinit var catalogService: CatalogService

    @Test
    fun `testInitialProductsSeededContainsAtLeast100ProductsWithAccurateNutrition`() {
        val count = productRepository.count()
        assertTrue(count >= 100, "Database must contain >= 100 products from Liquibase seed, but found $count")

        // Verify staple nutrition products exist
        val buckwheat = seeded(1)
        assertNotNull(buckwheat, "Buckwheat must be seeded")
        assertEquals("Гречка отварная", buckwheat?.name)
        assertEquals("GRAIN", buckwheat?.category)
        assertEquals(BigDecimal("92.00"), buckwheat?.caloriesPer100g)
        assertEquals(BigDecimal("3.38"), buckwheat?.proteinsPer100g)

        val chicken = seeded(57)
        assertNotNull(chicken, "Chicken breast must be seeded")
        assertEquals("Куриная грудка отварная", chicken?.name)
        assertEquals("POULTRY", chicken?.category)
        assertEquals(BigDecimal("151.00"), chicken?.caloriesPer100g)
        assertEquals(BigDecimal("28.98"), chicken?.proteinsPer100g)

        val cottageCheese = seeded(31)
        assertNotNull(cottageCheese, "Cottage cheese 5% must be seeded")
        assertEquals("Творог рассыпчатый 5%", cottageCheese?.name)
        assertEquals("DAIRY", cottageCheese?.category)
        assertEquals(BigDecimal("121.00"), cottageCheese?.caloriesPer100g)
        assertEquals(BigDecimal("16.00"), cottageCheese?.proteinsPer100g)

        val salmon = seeded(70)
        assertNotNull(salmon, "Salmon must be seeded")
        assertEquals("Лосось приготовленный", salmon?.name)
        assertEquals("FISH", salmon?.category)
        assertEquals(BigDecimal("206.00"), salmon?.caloriesPer100g)

        val oliveOil = seeded(104)
        assertNotNull(oliveOil, "Olive oil must be seeded")
        assertEquals("Масло оливковое Extra Virgin", oliveOil?.name)
        assertEquals("OILS_FATS", oliveOil?.category)
        assertEquals(BigDecimal("898.00"), oliveOil?.caloriesPer100g)
    }

    @Test
    fun `general cards cover everyday food, carry no invented barcodes and are priced in both regions`() {
        val general = (201..295).map { requireNotNull(seeded(it)) { "General card $it" } }
        assertEquals("Пельмени отварные", general.first { it.name.startsWith("Пельмени") }.name)
        general.forEach { card ->
            assertTrue(card.description.orEmpty().startsWith("Общая карточка"), card.name)
            val regions = regionalPriceRepository.findByProductId(card.id).map { it.region.id }
            assertEquals(2, regions.size, card.name)
        }
        assertEquals(null, seeded(1)?.barcode)
        assertEquals(null, seeded(112)?.barcode)
    }

    @Test
    fun `ready food counted by piece keeps its piece weight`() {
        assertEquals(BigDecimal("50.00"), seeded(261)?.pieceWeightGrams)
        assertEquals(BigDecimal("30.00"), seeded(282)?.pieceWeightGrams)
        assertEquals(null, seeded(273)?.pieceWeightGrams)
    }

    private fun seeded(number: Int) =
        productRepository.findById(UUID.fromString("20000000-0000-0000-0000-000000000%03d".format(number))).orElse(null)

    @Test
    fun `testInitialRegionsSeededContainsActiveRegions`() {
        assertTrue(regionRepository.count() >= 6, "Retired regions stay in the database")

        val offered = catalogService.getActiveRegions().map { it.name }.toSet()

        assertTrue(offered.containsAll(setOf("Москва", "Краснодарский край")), "offered: $offered")
        // Другие тесты заводят в той же базе свои регионы, поэтому проверяются именно выключенные.
        val retired = setOf("Санкт-Петербург", "Новосибирская область", "Свердловская область", "Республика Татарстан")
        assertTrue(offered.none { it in retired }, "offered: $offered")
    }

    @Test
    fun `a retired region kept in a profile is priced as all offered regions`() {
        val buckwheatId = UUID.fromString("20000000-0000-0000-0000-000000000001")
        val spbId = UUID.fromString("10000000-0000-0000-0000-000000000002")

        val average = catalogService.getAveragePrices(listOf(buckwheatId), regionId = null)
        val retired = catalogService.getAveragePrices(listOf(buckwheatId), regionId = spbId)
        assertEquals(average, retired)

        val card = catalogService.getProductWithPrices(buckwheatId)
        assertEquals(
            setOf("Москва", "Краснодарский край"),
            card
                .toProto(spbId)
                .pricesList
                .map { it.regionName }
                .toSet(),
        )
        assertEquals(listOf("Москва"), card.toProto(MOSCOW_ID).pricesList.map { it.regionName })
    }

    @Test
    fun `testInitialRegionalPricesSeededContainsSufficientPriceRecords`() {
        val count = regionalPriceRepository.count()
        assertTrue(count >= 600, "Database must contain >= 600 regional prices, but found $count")
    }

    @Test
    fun `testGetAveragePricesCalculatesAccurateAverageAcrossAllRegions`() {
        val buckwheatId = UUID.fromString("20000000-0000-0000-0000-000000000001")
        val averages = catalogService.getAveragePrices(listOf(buckwheatId), regionId = null)

        assertEquals(1, averages.size)
        val item = averages[0]
        assertEquals(buckwheatId, item.productId)
        assertEquals(2, item.regionCount)
        assertEquals("RUB", item.currency)
        // Килограмм готовой гречки выходит из 1/3.40 кг крупы: средняя сухая 97.38 даёт 28.64.
        assertTrue(
            item.averagePrice in BigDecimal("28.50")..BigDecimal("28.80"),
            "Expected avg price ~28.64, but got ${item.averagePrice}",
        )
    }

    @Test
    fun `testGetAveragePricesFilteredBySpecificRegionReturnsExactRegionalPrice`() {
        val buckwheatId = UUID.fromString("20000000-0000-0000-0000-000000000001")
        val moscowId = UUID.fromString("10000000-0000-0000-0000-000000000001")

        val moscowPrices = catalogService.getAveragePrices(listOf(buckwheatId), regionId = moscowId)

        assertEquals(1, moscowPrices.size)
        val item = moscowPrices[0]
        assertEquals(buckwheatId, item.productId)
        assertEquals(1, item.regionCount)
        assertEquals("RUB", item.currency)
        assertEquals(BigDecimal("30.74"), item.averagePrice)
    }

    @Test
    fun `eggs are counted by piece and priced per kilogram instead of per ten`() {
        val eggs = requireNotNull(seeded(65))
        assertEquals("Яйцо куриное С0 вареное", eggs.name)
        assertEquals(BigDecimal("60.00"), eggs.pieceWeightGrams)

        val moscowId = UUID.fromString("10000000-0000-0000-0000-000000000001")
        val price = requireNotNull(regionalPriceRepository.findByProductIdAndRegionId(eggs.id, moscowId))
        assertEquals("KG", price.unit)
        // 143 рубля за десяток по 600 г съедобной части.
        assertEquals(0, price.price.compareTo(BigDecimal("238.33")), "got ${price.price}")
    }

    @Test
    fun `testEpicaYogurtProductAndPriceSeeded`() {
        val epicaId = UUID.fromString("20000000-0000-0000-0000-000000000112")
        val epica = productRepository.findById(epicaId).orElse(null)
        assertNotNull(epica, "Йогурт Epica must be seeded")
        assertEquals("Йогурт Epica", epica?.name)
        assertEquals("DAIRY", epica?.category)
        assertEquals(BigDecimal("65.38"), epica?.caloriesPer100g)
        assertEquals(BigDecimal("3.79"), epica?.proteinsPer100g)
        assertEquals(BigDecimal("0.96"), epica?.fatsPer100g)
        assertEquals(BigDecimal("10.62"), epica?.carbsPer100g)

        val moscowId = UUID.fromString("10000000-0000-0000-0000-000000000001")
        val regionalPrices = regionalPriceRepository.findByProductId(epicaId)
        assertEquals(6, regionalPrices.size)
        regionalPrices.forEach { price ->
            assertEquals("RUB", price.currency)
            assertEquals("KG", price.unit)
            assertEquals(0, price.price.compareTo(BigDecimal("730.77")), "Expected 730.77 but got ${price.price}")
        }

        val prices = catalogService.getAveragePrices(listOf(epicaId), regionId = moscowId)
        assertEquals(1, prices.size)
        assertEquals("RUB", prices[0].currency)
        assertEquals(BigDecimal("730.77"), prices[0].averagePrice)
    }
}
