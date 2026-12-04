package dev.andre.nutritionist.catalog.seed

import dev.andre.nutritionist.catalog.AbstractPostgresIntegrationTest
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
        val buckwheat = productRepository.findByBarcode("4607001000011")
        assertNotNull(buckwheat, "Buckwheat must be seeded")
        assertEquals("Гречка отварная", buckwheat?.name)
        assertEquals("GRAIN", buckwheat?.category)
        assertEquals(BigDecimal("92.00"), buckwheat?.caloriesPer100g)
        assertEquals(BigDecimal("3.38"), buckwheat?.proteinsPer100g)

        val chicken = productRepository.findByBarcode("4607001000578")
        assertNotNull(chicken, "Chicken breast must be seeded")
        assertEquals("Куриная грудка отварная", chicken?.name)
        assertEquals("POULTRY", chicken?.category)
        assertEquals(BigDecimal("151.00"), chicken?.caloriesPer100g)
        assertEquals(BigDecimal("28.98"), chicken?.proteinsPer100g)

        val cottageCheese = productRepository.findByBarcode("4607001000318")
        assertNotNull(cottageCheese, "Cottage cheese 5% must be seeded")
        assertEquals("Творог рассыпчатый 5%", cottageCheese?.name)
        assertEquals("DAIRY", cottageCheese?.category)
        assertEquals(BigDecimal("121.00"), cottageCheese?.caloriesPer100g)
        assertEquals(BigDecimal("16.00"), cottageCheese?.proteinsPer100g)

        val salmon = productRepository.findByBarcode("4607001000707")
        assertNotNull(salmon, "Salmon must be seeded")
        assertEquals("Лосось приготовленный", salmon?.name)
        assertEquals("FISH", salmon?.category)
        assertEquals(BigDecimal("206.00"), salmon?.caloriesPer100g)

        val oliveOil = productRepository.findByBarcode("4607001001049")
        assertNotNull(oliveOil, "Olive oil must be seeded")
        assertEquals("Масло оливковое Extra Virgin", oliveOil?.name)
        assertEquals("OILS_FATS", oliveOil?.category)
        assertEquals(BigDecimal("898.00"), oliveOil?.caloriesPer100g)
    }

    @Test
    fun `testInitialRegionsSeededContainsActiveRegions`() {
        val count = regionRepository.count()
        assertTrue(count >= 6, "Database must contain >= 6 Russian regions, but found $count")

        val moscow = regionRepository.findByName("Москва")
        assertNotNull(moscow)
        assertTrue(moscow?.isActive == true)

        val spb = regionRepository.findByName("Санкт-Петербург")
        assertNotNull(spb)
        assertTrue(spb?.isActive == true)

        val nsk = regionRepository.findByName("Новосибирская область")
        assertNotNull(nsk)
        assertTrue(nsk?.isActive == true)

        val ekb = regionRepository.findByName("Свердловская область")
        assertNotNull(ekb)
        assertTrue(ekb?.isActive == true)

        val krd = regionRepository.findByName("Краснодарский край")
        assertNotNull(krd)
        assertTrue(krd?.isActive == true)

        val tatarstan = regionRepository.findByName("Республика Татарстан")
        assertNotNull(tatarstan)
        assertTrue(tatarstan?.isActive == true)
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
        assertEquals(6, item.regionCount)
        assertEquals("RUB", item.currency)
        // Килограмм готовой гречки выходит из 1/3.40 кг крупы: средняя сухая 95.79 даёт 28.17.
        assertTrue(
            item.averagePrice in BigDecimal("28.00")..BigDecimal("28.40"),
            "Expected avg price ~28.17, but got ${item.averagePrice}",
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
        val eggs = requireNotNull(productRepository.findByBarcode("4607001000653"))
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
