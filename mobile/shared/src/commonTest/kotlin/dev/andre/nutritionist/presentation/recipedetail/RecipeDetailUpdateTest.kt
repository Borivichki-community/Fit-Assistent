package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.RegionalPrice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RecipeDetailUpdateTest {

    private val update = RecipeDetailUpdate()
    private val mapper = RecipeDetailUiStateMapper()

    @Test
    fun `a viewed recipe shows ingredients for the chosen portion and an edited one shows the whole recipe`() {
        val editing = requireNotNull(
            update.update(RecipeDetailState(), RecipeDetailEvent.Ui.Init(isEditable = true)).state,
        )
        val oats = Product(
            id = ProductId("p-oats"),
            name = "Овсянка",
            category = "GRAINS",
            nutritionPer100g = NutritionFacts(350.0, 12.0, 6.0, 60.0),
            prices = emptyList(),
        )
        val withOats = requireNotNull(update.update(editing, RecipeDetailEvent.Ui.IngredientAdded(oats, 200.0)).state)

        assertEquals("200 г", mapper.map(withOats).ingredients.single().weightLabel)

        // Просмотр: порция в два раза меньше всего рецепта, и продукт показан вдвое меньше.
        val viewing = withOats.copy(isEditable = false, portionGrams = 100.0)
        val shown = mapper.map(viewing)
        assertEquals("100 г", shown.ingredients.single().weightLabel)
        assertTrue("на вашу порцию" in shown.ingredientsCountLabel)
        assertEquals(200.0, shown.ingredients.single().weightGrams)
    }

    @Test
    fun `Adding ingredient recalculates KBJU per 100g and KG cost, and manual KBJU cannot override`() {
        val init = requireNotNull(
            update.update(RecipeDetailState(), RecipeDetailEvent.Ui.Init(isEditable = true)).state,
        )
        assertEquals("0 г", mapper.map(init).portionWeightLabel)
        assertEquals("0 г", mapper.map(init).totalWeightLabel)
        val withTitle = requireNotNull(update.update(init, RecipeDetailEvent.Ui.TitleChanged("Овсянка с говядиной")).state)
        val oats = Product(
            id = ProductId("p-oats"),
            name = "Овсянка",
            category = "GRAINS",
            nutritionPer100g = NutritionFacts(350.0, 12.0, 6.0, 60.0),
            prices = listOf(RegionalPrice("rp", ProductId("p-oats"), RegionId("r"), Price(Money.fromRubles(30.0), "100G"))),
        )
        val beef = Product(
            id = ProductId("p-beef"),
            name = "Говядина оковалок",
            category = "MEAT",
            nutritionPer100g = NutritionFacts(150.0, 20.0, 7.0, 0.0),
            prices = listOf(RegionalPrice("rp2", ProductId("p-beef"), RegionId("r"), Price(Money.fromRubles(685.33), "KG"))),
        )

        val step1 = requireNotNull(update.update(withTitle, RecipeDetailEvent.Ui.IngredientAdded(oats, 100.0)).state)
        val step2 = requireNotNull(update.update(step1, RecipeDetailEvent.Ui.IngredientAdded(beef, 150.0)).state)

        assertFalse(step2.manualNutritionOverride)
        val uiAuto = mapper.map(step2)
        // oats: 350 kcal, 30 RUB (100G); beef: 225 kcal, 685.33 * 0.15 = 102.80 RUB (KG)
        // total = 575 kcal / 250g = 230 kcal / 100g; total cost = 132.80 RUB
        assertEquals("230 ккал / 100 г", uiAuto.per100gSummaryLabel)
        assertEquals("132,80 ₽", uiAuto.totalCostLabel)
        assertEquals("250 г", uiAuto.totalWeightLabel)
        assertEquals("250 г", uiAuto.portionWeightLabel)
        assertEquals("53,12 ₽ / 100 г", uiAuto.portionUnitPriceLabel)
        assertFalse("#ПП" in uiAuto.tags)
        val increment = RecipeDetailEvent.Ui.PortionDelta(0.5)
        val oneAndHalf = requireNotNull(update.update(step2, increment).state)
        val two = requireNotNull(update.update(oneAndHalf, increment).state)
        assertEquals(375.0, oneAndHalf.portionGrams)
        assertEquals(500.0, two.portionGrams)
        val ingredientClick = RecipeDetailEvent.Ui.IngredientClicked(step2.ingredients.last().id)
        assertEquals(listOf(RecipeDetailNews.NavigateToIngredient(beef.id)), update.update(step2, ingredientClick).news)
        assertEquals("102,80 ₽", uiAuto.ingredients[1].costLabel)

        val attemptOverride = update.update(step2, RecipeDetailEvent.Ui.CaloriesChanged("999"))
        val stateAfterAttempt = attemptOverride.state ?: step2
        assertFalse(stateAfterAttempt.manualNutritionOverride)
        val draft = RecipeDetailUpdate.buildDraftRecipe(stateAfterAttempt)
        assertEquals(230.0, draft.nutrition.calories)
        assertFalse(draft.overrideNutrition)
    }

    @Test
    fun `slot chosen in the diary survives loading a dish of another meal type`() {
        val recipe = Recipe(
            id = RecipeId("soup"),
            title = "Борщ",
            nutrition = NutritionFacts(100.0, 5.0, 3.0, 8.0),
            mealType = MealType.LUNCH,
        )
        val loaded = RecipeDetailEvent.Internal.Loaded(recipe, null, emptyMap(), null, false, 2_000)

        val fromSlot = requireNotNull(
            update.update(RecipeDetailState(), RecipeDetailEvent.Ui.Init(recipeId = recipe.id, mealType = MealType.BREAKFAST)).state,
        )
        assertEquals(MealType.BREAKFAST, requireNotNull(update.update(fromSlot, loaded).state).targetMealType)

        val fromCatalog = requireNotNull(
            update.update(RecipeDetailState(), RecipeDetailEvent.Ui.Init(recipeId = recipe.id)).state,
        )
        val dinnerDish = loaded.copy(recipe = recipe.copy(mealType = MealType.DINNER))
        assertEquals(MealType.DINNER, requireNotNull(update.update(fromCatalog, dinnerDish).state).targetMealType)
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

    @Test
    fun `IngredientRemoved emits Undo news and UndoRemoveIngredient restores ingredient at original index`() {
        val init = requireNotNull(
            update.update(RecipeDetailState(), RecipeDetailEvent.Ui.Init(isEditable = true)).state,
        )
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

        val withOats = requireNotNull(update.update(init, RecipeDetailEvent.Ui.IngredientAdded(oats, 100.0)).state)
        val withBoth = requireNotNull(update.update(withOats, RecipeDetailEvent.Ui.IngredientAdded(banana, 100.0)).state)
        assertEquals(2, withBoth.ingredients.size)
        val oatsId = withBoth.ingredients.first().id

        val removed = update.update(withBoth, RecipeDetailEvent.Ui.IngredientRemoved(oatsId))
        val afterRemove = requireNotNull(removed.state)
        assertEquals(1, afterRemove.ingredients.size)
        assertEquals("Банан", afterRemove.ingredients.single().name)
        assertEquals(
            listOf(RecipeDetailNews.ShowUndoRemoveIngredient("Ингредиент «Овсянка» удалён")),
            removed.news,
        )

        val undone = update.update(afterRemove, RecipeDetailEvent.Ui.UndoRemoveIngredient)
        val afterUndo = requireNotNull(undone.state)
        assertEquals(2, afterUndo.ingredients.size)
        assertEquals("Овсянка", afterUndo.ingredients[0].name)
        assertEquals("Банан", afterUndo.ingredients[1].name)
        assertEquals(null, afterUndo.lastRemovedIngredient)
    }

    @Test
    fun `Liking a new unsaved recipe saves the whole recipe with its ingredients`() {
        val init = requireNotNull(
            update.update(RecipeDetailState(), RecipeDetailEvent.Ui.Init(isEditable = true)).state,
        )
        val titled = requireNotNull(update.update(init, RecipeDetailEvent.Ui.TitleChanged("Овсянка")).state)
        val oats = Product(
            id = ProductId("p-oats"),
            name = "Овсянка",
            category = "GRAINS",
            nutritionPer100g = NutritionFacts(350.0, 12.0, 6.0, 60.0),
        )
        val withIngredient = requireNotNull(
            update.update(titled, RecipeDetailEvent.Ui.IngredientAdded(oats, 100.0)).state,
        )

        val liked = update.update(withIngredient, RecipeDetailEvent.Ui.ToggleFavorite)

        val save = assertIs<RecipeDetailCommand.Save>(liked.commands.single())
        assertTrue(save.isFavorite)
        assertTrue(save.persistDraft)
        assertTrue(save.isCreateMode)
        assertEquals(listOf("Овсянка"), save.recipe.ingredients.map { it.name })
        assertTrue(liked.state?.isFavorite == true)
    }

    @Test
    fun `Liking a new recipe without a title asks for the title and saves nothing`() {
        val init = requireNotNull(
            update.update(RecipeDetailState(), RecipeDetailEvent.Ui.Init(isEditable = true)).state,
        )

        val liked = update.update(init, RecipeDetailEvent.Ui.ToggleFavorite)

        assertTrue(liked.commands.isEmpty())
        assertEquals(listOf(RecipeDetailNews.ShowSnackbar("Введите название рецепта")), liked.news)
    }
}
