package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.domain.calculator.PieceSteps
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.RegionalPrice
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.presentation.addmeal.AddMealItemMapper.toSearchItemUiModel
import dev.andre.nutritionist.presentation.mappers.MealRecordUiMapper.toUiModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class ProductPortionTest {

    private val update = ProductDetailUpdate()
    private val mapper = ProductDetailUiStateMapper()
    private val eggId = ProductId("egg")
    private val egg = Product(
        id = eggId,
        name = "Яйцо куриное С0 вареное",
        category = "POULTRY",
        nutritionPer100g = NutritionFacts(calories = 155.0, proteins = 12.58, fats = 10.61, carbs = 1.12),
        prices = listOf(
            RegionalPrice("price", eggId, RegionId("RU-MOW"), Price(Money.fromRubles(238.0), "KG")),
        ),
        pieceWeightGrams = 60.0,
    )

    @Test
    fun `a product counted by piece opens with one piece and steps by whole pieces`() {
        val opened = open(egg)
        val shown = mapper.map(opened)

        assertEquals(60.0, opened.portionGrams)
        assertTrue(shown.isPortionInPieces)
        assertEquals("1", shown.portionAmountInput)
        assertEquals("1 шт · 60 г", shown.portionWeightLabel)
        assertEquals("93 ккал", shown.portionCaloriesLabel)
        assertEquals("1 шт = 60 г", shown.pieceHint)

        val two = reduce(opened, ProductDetailEvent.Ui.PortionStepped(isUp = true))
        assertEquals(120.0, two.portionGrams)
        assertEquals("2 шт · 120 г", mapper.map(two).portionWeightLabel)
        val half = reduce(opened, ProductDetailEvent.Ui.PortionStepped(isUp = false))
        assertEquals(30.0, half.portionGrams)
        assertEquals("0,5", mapper.map(half).portionAmountInput)
    }

    @Test
    fun `typed amounts follow the chosen unit and switching units keeps a round number of pieces`() {
        val three = reduce(open(egg), ProductDetailEvent.Ui.PortionAmountChanged("3"))
        assertEquals(180.0, three.portionGrams)

        val grams = reduce(three, ProductDetailEvent.Ui.PortionUnitSelected(inPieces = false))
        assertEquals("180", mapper.map(grams).portionAmountInput)
        val typed = reduce(grams, ProductDetailEvent.Ui.PortionAmountChanged("100"))
        assertEquals(100.0, typed.portionGrams)
        val pieces = reduce(typed, ProductDetailEvent.Ui.PortionUnitSelected(inPieces = true))
        assertEquals(90.0, pieces.portionGrams)

        // Недописанное число не обнуляет порцию.
        val unfinished = reduce(typed, ProductDetailEvent.Ui.PortionAmountChanged(""))
        assertEquals(100.0, unfinished.portionGrams)
        assertEquals("", mapper.map(unfinished).portionAmountInput)
    }

    @Test
    fun `a product without a piece weight is counted in grams only`() {
        val opened = open(egg.copy(pieceWeightGrams = null))

        assertEquals(100.0, opened.portionGrams)
        assertFalse(mapper.map(opened).canCountPieces)
        assertNull(mapper.map(opened).pieceHint)
        assertEquals(110.0, reduce(opened, ProductDetailEvent.Ui.PortionStepped(isUp = true)).portionGrams)
        val same = reduce(opened, ProductDetailEvent.Ui.PortionUnitSelected(inPieces = true))
        assertFalse(same.isPortionInPieces)
    }

    @Test
    fun `diary rows and search results count pieces`() {
        val row = record(weight = 120.0).toUiModel(productPieceWeight = 60.0)
        assertEquals("Штук: 2", row.portionsLabel)
        assertTrue(row.isCountedInPieces)
        assertEquals("Порций: 1,2", record(weight = 120.0).toUiModel().portionsLabel)

        val found = egg.toSearchItemUiModel()
        assertEquals("1 шт · 60 г", found.portionLabel)
        assertEquals("93 ккал", found.caloriesLabel)
    }

    @Test
    fun `pieces step to the neighbouring whole number`() {
        assertEquals(2.0, PieceSteps.next(1.5, isUp = true))
        assertEquals(1.0, PieceSteps.next(1.5, isUp = false))
        assertEquals(0.5, PieceSteps.next(1.0, isUp = false))
        assertEquals(1.0, PieceSteps.next(0.5, isUp = true))
    }

    private fun open(product: Product): ProductDetailState {
        val initial = reduce(ProductDetailState(), ProductDetailEvent.Ui.Init(productId = product.id))
        return reduce(
            initial,
            ProductDetailEvent.Internal.Loaded(
                product = product,
                mealRecord = null,
                currentUserId = null,
                isFavorite = false,
                dailyTargetCalories = 2000,
            ),
        )
    }

    private fun reduce(state: ProductDetailState, event: ProductDetailEvent): ProductDetailState =
        update.update(state, event).state ?: state

    private fun record(weight: Double) = MealRecord(
        id = MealRecordId("record"),
        mealType = MealType.BREAKFAST,
        recordedAt = Instant.parse("2026-12-04T08:00:00Z"),
        sourceType = EntrySourceType.PRODUCT,
        sourceId = eggId.raw,
        nameSnapshot = egg.name,
        weightGrams = weight,
        nutrition = egg.nutritionPer100g * (weight / 100.0),
        cost = null,
        idempotencyKey = IdempotencyKey("key"),
        syncStatus = SyncStatus.SYNCED,
    )
}
