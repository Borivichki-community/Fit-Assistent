package dev.andre.nutritionist.domain.calculator

import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Price
import kotlin.test.Test
import kotlin.test.assertEquals

class ProductPriceCalculatorTest {

    @Test
    fun `calculates KG price accurately for beef 150g instead of multiplying by 100g`() {
        // Говядина оковалок 685.33 ₽ / KG за 150 г -> 102.80 ₽ (= 10280 копеек), а не 1028 ₽!
        val price = Price(amount = Money.fromRubles(685.33), unit = "KG")
        val cost = ProductPriceCalculator.calculatePortionCost(price = price, weightGrams = 150.0)
        assertEquals(10280L, cost.amountMinor)
    }

    @Test
    fun `calculates 100G and UNIT prices accurately`() {
        val price100g = Price(amount = Money.fromRubles(120.0), unit = "100G")
        assertEquals(18000L, ProductPriceCalculator.calculatePortionCost(price100g, 150.0).amountMinor)

        val unitPrice = Price(amount = Money.fromRubles(95.0), unit = "UNIT")
        assertEquals(9500L, ProductPriceCalculator.calculatePortionCost(unitPrice, 100.0).amountMinor)
    }

    @Test
    fun `per100gCost normalizes KG price by dividing by 10`() {
        val kgPrice = Price(amount = Money.fromRubles(655.42), unit = "KG")
        assertEquals(6554L, ProductPriceCalculator.per100gCost(kgPrice).amountMinor)
    }
}
