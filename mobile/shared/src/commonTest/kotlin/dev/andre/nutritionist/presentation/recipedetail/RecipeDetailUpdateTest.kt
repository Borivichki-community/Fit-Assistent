package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.RegionalPrice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecipeDetailUpdateTest {

    private val update = RecipeDetailUpdate()
    private val mapper = RecipeDetailUiStateMapper()

    @Test
    fun `Adding ingredient recalculates KBJU per 100g and total cost, and manual override takes precedence`() {
        val init = requireNotNull(
            update.update(RecipeDetailState(), RecipeDetailEvent.Ui.Init(isEditable = true)).state,
        )
        val withTitle = requireNotNull(update.update(init, RecipeDetailEvent.Ui.TitleChanged("Овсянка с бананом")).state)
        val oats = Product(
            id = ProductId("p-oats"),
            name = "Овсянка",
            category = "GRAINS",
            nutritionPer100g = NutritionFacts(350.0, 12.0, 6.0, 60.0),
            prices = listOf(RegionalPrice("rp", ProductId("p-oats"), RegionId("r"), Price(Money.fromRubles(30.0), "100G"))),
        )
        val banana = Product(
            id = ProductId("p-banana"),
            name = "Банан",
            category = "FRUITS",
            nutritionPer100g = NutritionFacts(90.0, 1.0, 0.2, 22.0),
            prices = listOf(RegionalPrice("rp2", ProductId("p-banana"), RegionId("r"), Price(Money.fromRubles(20.0), "100G"))),
        )

        val step1 = requireNotNull(update.update(withTitle, RecipeDetailEvent.Ui.IngredientAdded(oats, 100.0)).state)
        val step2 = requireNotNull(update.update(step1, RecipeDetailEvent.Ui.IngredientAdded(banana, 100.0)).state)

        assertFalse(step2.manualNutritionOverride)
        val uiAuto = mapper.map(step2)
        // Average of 350 and 90 over 200g = 220 kcal / 100g; cost = 30 + 20 = 50 RUB
        assertEquals("220 ккал / 100 г", uiAuto.per100gSummaryLabel)
        assertEquals("50 ₽", uiAuto.totalCostLabel)
        assertEquals("200 г", uiAuto.totalWeightLabel)

        val overridden = requireNotNull(update.update(step2, RecipeDetailEvent.Ui.CaloriesChanged("310")).state)
        assertTrue(overridden.manualNutritionOverride)
        val draft = RecipeDetailUpdate.buildDraftRecipe(overridden)
        assertEquals(310.0, draft.nutrition.calories)
        assertTrue(draft.overrideNutrition)
    }

    @Test
    fun `PublishClicked sets Save and Publish command even on forked public recipe`() {
        val base = RecipeDetailState(
            recipeId = RecipeId("sys-1"),
            isEditable = true,
            visibility = ContentVisibility.PUBLIC,
            title = "Системный рецепт",
            caloriesPer100gInput = "200",
            proteinsPer100gInput = "10",
            fatsPer100gInput = "5",
            carbsPer100gInput = "25",
            content = RecipeDetailState.Content.Ready(),
        )
        val res = update.update(base, RecipeDetailEvent.Ui.PublishClicked)
        assertEquals(1, res.commands.size)
        val cmd = res.commands.single() as RecipeDetailCommand.Publish
        assertFalse(cmd.isOwnedByUser)
    }
}
