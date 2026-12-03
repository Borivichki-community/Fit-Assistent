package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.domain.model.ContentVisibility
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
import dev.andre.nutritionist.domain.model.UserId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

class ProductDetailUpdateTest {

    private val update = ProductDetailUpdate()
    private val mapper = ProductDetailUiStateMapper()

    @Test
    fun `PortionDelta recalculates portion calories macros and price cleanly`() {
        val loaded = ProductDetailState(
            productId = ProductId("p-1"),
            isEditable = false,
            name = "Овсянка",
            caloriesInput = "350",
            proteinsInput = "12",
            fatsInput = "6",
            carbsInput = "60",
            priceInput = "40",
            portionGrams = 100.0,
            dailyTargetCalories = 2000,
            content = ProductDetailState.Content.Ready(),
        )
        val step1 = requireNotNull(update.update(loaded, ProductDetailEvent.Ui.PortionDelta(100.0)).state)
        val ui = mapper.map(step1)
        assertEquals(200.0, ui.portionGrams)
        assertEquals("200 г", ui.portionWeightLabel)
        assertEquals("700 ккал", ui.portionCaloriesLabel)
        assertEquals("80 ₽", ui.portionPriceLabel)
    }

    @Test
    fun `Editing is blocked when isEditable is false`() {
        val readOnly = ProductDetailState(
            productId = ProductId("p-1"),
            isEditable = false,
            name = "Гречка",
            content = ProductDetailState.Content.Ready(),
        )
        val editAttempt = update.update(readOnly, ProductDetailEvent.Ui.NameChanged("Взлом"))
        assertEquals(null, editAttempt.state)
        val saveAttempt = update.update(readOnly, ProductDetailEvent.Ui.SaveClicked)
        assertTrue(saveAttempt.commands.isEmpty())
    }

    @Test
    fun `SaveClicked in editable diary mode emits Save command with mealRecord`() {
        val product = Product(
            id = ProductId("p-1"),
            name = "Гречка",
            category = "GRAINS",
            nutritionPer100g = NutritionFacts(330.0, 12.6, 3.3, 62.0),
            authorId = UserId("usr-1"),
            visibility = ContentVisibility.PRIVATE,
            prices = listOf(RegionalPrice("rp-1", ProductId("p-1"), RegionId("r-1"), Price(Money.fromRubles(450.0), "KG"))),
        )
        val rec = MealRecord(
            id = MealRecordId("m-1"),
            mealType = MealType.LUNCH,
            recordedAt = Instant.fromEpochMilliseconds(1_794_000_000_000L),
            sourceType = dev.andre.nutritionist.domain.model.EntrySourceType.PRODUCT,
            sourceId = "p-1",
            nameSnapshot = "Гречка",
            weightGrams = 150.0,
            nutrition = NutritionFacts(495.0, 18.9, 4.95, 93.0),
        )
        val init = requireNotNull(
            update.update(
                ProductDetailState(),
                ProductDetailEvent.Ui.Init(productId = product.id, isEditable = true, mealRecordId = rec.id),
            ).state,
        )
        val loaded = ProductDetailEvent.Internal.Loaded(
            product = product,
            mealRecord = rec,
            currentUserId = UserId("usr-1"),
            isFavorite = false,
            dailyTargetCalories = 2000,
        )
        val ready = requireNotNull(update.update(init, loaded).state)
        val snapshot = loaded.copy(product = null, mealRecord = rec.copy(cost = Money.fromMinor(6750L)))
        val offline = requireNotNull(update.update(init, snapshot).state)
        assertEquals("67,50 ₽", mapper.map(offline).portionPriceLabel)
        val ui = mapper.map(ready)
        assertFalse(ui.isCreateMode)
        assertEquals("на 100 г", ui.priceBasisLabel)
        assertEquals("67,50 ₽", ui.portionPriceLabel)
        assertFalse("#ПП" in ui.tags)
        assertEquals(null, update.update(ready, ProductDetailEvent.Ui.PriceUnitChanged("KG")).state)
        val savedAttempt = update.update(ready, ProductDetailEvent.Ui.SaveClicked)
        val cmd = assertIs<ProductDetailCommand.Save>(savedAttempt.commands.single())
        assertEquals(rec.id, cmd.mealRecordId)
        assertTrue(cmd.isOwnedByUser)
        assertEquals("100G", cmd.priceUnit)
    }

    @Test
    fun `Liking a new unsaved product saves the whole card instead of a bare snapshot`() {
        val draft = ProductDetailState(
            isEditable = true,
            name = "Домашний творог",
            caloriesInput = "120",
            proteinsInput = "18",
            fatsInput = "4",
            carbsInput = "3",
            content = ProductDetailState.Content.Ready(),
        )

        val liked = update.update(draft, ProductDetailEvent.Ui.ToggleFavorite)

        val save = assertIs<ProductDetailCommand.Save>(liked.commands.single())
        assertTrue(save.isFavorite)
        assertTrue(save.persistDraft)
        assertEquals(null, save.existingProductId)
        assertEquals("Домашний творог", save.product.name)
        assertEquals(120.0, save.product.nutritionPer100g.calories)
        assertTrue(liked.state?.isFavorite == true)
        assertTrue((liked.state?.content as? ProductDetailState.Content.Ready)?.isSaving == true)
    }

    @Test
    fun `Liking a new product without a name asks for the name and saves nothing`() {
        val draft = ProductDetailState(isEditable = true, content = ProductDetailState.Content.Ready())

        val liked = update.update(draft, ProductDetailEvent.Ui.ToggleFavorite)

        assertTrue(liked.commands.isEmpty())
        assertEquals(listOf(ProductDetailNews.ShowSnackbar("Введите название продукта")), liked.news)
    }

    @Test
    fun `leaving an edited own card saves it and leaving an untouched card does not`() {
        val product = Product(
            id = ProductId("p-1"),
            name = "Гречка",
            category = "GRAINS",
            nutritionPer100g = NutritionFacts(330.0, 12.6, 3.3, 62.0),
            authorId = UserId("usr-1"),
        )
        val init = requireNotNull(
            update.update(ProductDetailState(), ProductDetailEvent.Ui.Init(productId = product.id, isEditable = true)).state,
        )
        val ready = requireNotNull(
            update.update(
                init,
                ProductDetailEvent.Internal.Loaded(product = product, mealRecord = null, currentUserId = UserId("usr-1"), isFavorite = false, dailyTargetCalories = 2000),
            ).state,
        )

        val untouched = update.update(ready, ProductDetailEvent.Ui.BackRequested)
        assertTrue(untouched.commands.isEmpty())
        assertEquals(listOf<ProductDetailNews>(ProductDetailNews.Leave), untouched.news)

        val renamed = requireNotNull(update.update(ready, ProductDetailEvent.Ui.NameChanged("Гречка ядрица")).state)
        val leaving = update.update(renamed, ProductDetailEvent.Ui.BackRequested)
        val save = assertIs<ProductDetailCommand.Save>(leaving.commands.single())
        assertEquals("Гречка ядрица", save.product.name)
        assertTrue(save.persistDraft)

        val saved = update.update(requireNotNull(leaving.state), ProductDetailEvent.Internal.Saved(save.product, updatedMealRecord = null))
        assertEquals(listOf<ProductDetailNews>(ProductDetailNews.Leave), saved.news)
    }
}
