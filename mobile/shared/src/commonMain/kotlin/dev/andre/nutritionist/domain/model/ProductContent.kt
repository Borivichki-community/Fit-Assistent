package dev.andre.nutritionist.domain.model

import dev.andre.nutritionist.domain.calculator.ProductPriceCalculator

/**
 * Совпадает ли то, что заполняет автор. Статус, фото и отметки читателей сюда не входят.
 * Изменение содержимого снимает опубликованную карточку с публикации.
 */
fun Product.hasSameContentAs(other: Product): Boolean =
    name == other.name &&
        barcode.orEmpty() == other.barcode.orEmpty() &&
        category == other.category &&
        nutritionPer100g == other.nutritionPer100g &&
        description.orEmpty() == other.description.orEmpty() &&
        manufacturer.orEmpty() == other.manufacturer.orEmpty() &&
        country.orEmpty() == other.country.orEmpty() &&
        shelfLife.orEmpty() == other.shelfLife.orEmpty() &&
        storageConditions.orEmpty() == other.storageConditions.orEmpty() &&
        tags == other.tags &&
        extraTags == other.extraTags &&
        pieceWeightGrams == other.pieceWeightGrams &&
        primaryPricePer100g() == other.primaryPricePer100g()

private fun Product.primaryPricePer100g(): Money? =
    prices.firstOrNull()?.price?.let { ProductPriceCalculator.per100gCost(it) }
