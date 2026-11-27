package dev.andre.nutritionist.domain.calculator

import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Price
import kotlin.math.roundToLong

/**
 * Единый доменный калькулятор стоимости продукта по единице измерения цены (KG / 100G / UNIT).
 */
object ProductPriceCalculator {

    private const val GRAMS_PER_KG = 1000.0
    private const val GRAMS_PER_100G = 100.0

    fun normalizeBasisGrams(unit: String): Double = when (unit.trim().uppercase()) {
        "KG", "КГ", "1000G", "1000Г", "1 КГ" -> GRAMS_PER_KG
        else -> GRAMS_PER_100G
    }

    fun calculatePortionCost(
        price: Price,
        weightGrams: Double,
    ): Money = calculatePortionCost(
        unitPrice = price.amount,
        unit = price.unit,
        weightGrams = weightGrams,
    )

    fun calculatePortionCost(
        unitPrice: Money,
        unit: String,
        weightGrams: Double,
    ): Money {
        if (unitPrice.amountMinor <= 0L || weightGrams <= 0.0) return Money.ZERO
        val basis = normalizeBasisGrams(unit)
        val minor = (unitPrice.amountMinor * (weightGrams / basis)).roundToLong().coerceAtLeast(0L)
        return Money.fromMinor(minor)
    }

    fun calculatePortionCostFromRubles(
        priceRubles: Double,
        unit: String,
        weightGrams: Double,
    ): Money {
        if (priceRubles <= 0.0 || weightGrams <= 0.0) return Money.ZERO
        val basis = normalizeBasisGrams(unit)
        val totalRubles = priceRubles * (weightGrams / basis)
        return Money.fromMinor((totalRubles * 100.0).roundToLong().coerceAtLeast(0L))
    }

    fun per100gCost(price: Price): Money = calculatePortionCost(price = price, weightGrams = GRAMS_PER_100G)

    fun formatBasisLabel(unit: String): String = when (unit.trim().uppercase()) {
        "KG", "КГ", "1000G", "1000Г", "1 КГ" -> "на 1 кг"
        "UNIT", "PIECE", "ШТ" -> "за 1 шт"
        else -> "на 100 г"
    }

    fun normalizeUnitCode(unit: String): String = when (unit.trim().uppercase()) {
        "KG", "КГ", "1000G", "1000Г", "1 КГ" -> "KG"
        "UNIT", "PIECE", "ШТ" -> "UNIT"
        else -> "100G"
    }
}
