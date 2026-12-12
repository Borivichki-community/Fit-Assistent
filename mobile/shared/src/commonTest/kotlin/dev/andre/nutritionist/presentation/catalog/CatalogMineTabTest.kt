package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Вкладка «Мои» в поиске блюд: свои и скопированные, избранное и всё, что записывалось в дневник. */
class CatalogMineTabTest {

    private val update = CatalogUpdate()
    private val mapper = CatalogUiStateMapper()
    private val me = UserId("me")

    private fun recipe(id: String, author: UserId? = UserId("chef")) = Recipe(
        id = RecipeId(id),
        title = "Блюдо $id",
        mealType = MealType.LUNCH,
        visibility = ContentVisibility.PUBLIC,
        authorId = author,
        nutrition = NutritionFacts(calories = 150.0, proteins = 10.0, fats = 5.0, carbs = 15.0),
    )

    private fun product(id: String, author: UserId? = null) = Product(
        id = ProductId(id),
        name = "Продукт $id",
        category = "Овощи",
        authorId = author,
        nutritionPer100g = NutritionFacts(calories = 40.0, proteins = 1.0, fats = 0.0, carbs = 8.0),
    )

    private fun stateWithEverything(): CatalogState {
        val loaded = CatalogState(currentUserId = me, content = CatalogState.Content.Success)
        val withFavorites = requireNotNull(
            update.update(
                loaded,
                CatalogEvent.Internal.FavoritesUpdated(products = listOf(product("fav-p")), recipes = listOf(recipe("fav"))),
            ).state,
        )
        val withDevice = requireNotNull(
            update.update(
                withFavorites,
                CatalogEvent.Internal.DeviceItemsUpdated(
                    products = listOf(product("own-p", author = me), product("diary-p"), product("seen-p")),
                    recipes = listOf(recipe("diary"), recipe("seen-in-search")),
                ),
            ).state,
        )
        return requireNotNull(
            update.update(
                withDevice,
                CatalogEvent.Internal.MineUpdated(
                    myRecipes = listOf(recipe("own", author = me), recipe("copy", author = me)),
                    diaryRecipeIds = setOf(RecipeId("diary")),
                    diaryProductIds = setOf(ProductId("diary-p")),
                ),
            ).state,
        )
    }

    @Test
    fun mineTabCollectsOwnCopiesFavoritesAndDiaryButNotEverythingSeenInSearch() {
        val mine = requireNotNull(update.update(stateWithEverything(), CatalogEvent.Ui.TabSelected(CatalogTab.MINE)).state)

        val ids = mapper.map(mine).items.map { it.id }.toSet()

        assertEquals(setOf("own", "copy", "fav", "diary", "fav-p", "own-p", "diary-p"), ids)
        assertEquals(CatalogState.Content.Success, mine.content)
    }

    @Test
    fun mineTabWorksOfflineAndDoesNotSearchTheServer() {
        val offline = stateWithEverything().copy(isOnline = false, content = CatalogState.Content.Offline)

        val next = update.update(offline, CatalogEvent.Ui.TabSelected(CatalogTab.MINE))

        assertTrue(next.commands.isEmpty())
        assertEquals(7, mapper.map(requireNotNull(next.state)).items.size)
    }

    @Test
    fun mineTabSearchesOnTheDevice() {
        val mine = requireNotNull(update.update(stateWithEverything(), CatalogEvent.Ui.TabSelected(CatalogTab.MINE)).state)

        val searched = update.update(mine, CatalogEvent.Ui.QueryChanged("diary"))

        assertTrue(searched.commands.none { it is CatalogCommand.SearchOnline })
        assertEquals(setOf("diary", "diary-p"), mapper.map(requireNotNull(searched.state)).items.map { it.id }.toSet())
    }

    @Test
    fun emptyMineTabShowsTheEmptyState() {
        val empty = CatalogState(currentUserId = me, content = CatalogState.Content.Success)

        val next = requireNotNull(update.update(empty, CatalogEvent.Ui.TabSelected(CatalogTab.MINE)).state)

        assertEquals(CatalogState.Content.Empty, next.content)
        assertIs<CatalogUiState.Content.Empty>(mapper.map(next).content)
    }

    @Test
    fun diaryEntryArrivingLaterAppearsInOpenMineTab() {
        val open = requireNotNull(
            update.update(CatalogState(currentUserId = me, content = CatalogState.Content.Success), CatalogEvent.Ui.TabSelected(CatalogTab.MINE)).state,
        )
        val withDevice = requireNotNull(
            update.update(open, CatalogEvent.Internal.DeviceItemsUpdated(emptyList(), listOf(recipe("soup")))).state,
        )
        assertEquals(CatalogState.Content.Empty, withDevice.content)

        val logged = requireNotNull(
            update.update(withDevice, CatalogEvent.Internal.MineUpdated(emptyList(), setOf(RecipeId("soup")), emptySet())).state,
        )

        assertEquals(CatalogState.Content.Success, logged.content)
        assertEquals(listOf("soup"), mapper.map(logged).items.map { it.id })
    }

    @Test
    fun cardOpenedFromMineIsEditableLikeFromFavorites() {
        val mine = requireNotNull(update.update(stateWithEverything(), CatalogEvent.Ui.TabSelected(CatalogTab.MINE)).state)

        val news = update.update(mine, CatalogEvent.Ui.ItemClicked("own", CatalogItemKind.RECIPE)).news.single()

        assertEquals(CatalogNews.NavigateToRecipeDetail(RecipeId("own"), isEditable = true), news)
    }

    @Test
    fun typeSwitchChoosesExactlyOneKind() {
        val products = update.update(CatalogState(), CatalogEvent.Ui.FilterTypeChosen(CatalogFilterType.PRODUCTS))
        val productsState = requireNotNull(products.state)
        assertEquals(setOf(CatalogFilterType.PRODUCTS), productsState.selectedTypes)
        assertEquals(CatalogFilterType.PRODUCTS, (products.commands.single() as CatalogCommand.SearchOnline).filterType)

        val recipes = requireNotNull(update.update(productsState, CatalogEvent.Ui.FilterTypeChosen(CatalogFilterType.RECIPES)).state)
        assertEquals(setOf(CatalogFilterType.RECIPES), recipes.selectedTypes)

        val all = requireNotNull(update.update(recipes, CatalogEvent.Ui.FilterTypeChosen(CatalogFilterType.ALL)).state)
        assertEquals(emptySet(), all.selectedTypes)
        assertEquals(CatalogFilterType.ALL, all.filterType)
    }

    @Test
    fun resetClearsRangesTagsTypesAndSourcesAndCountIsShown() {
        val opened = requireNotNull(
            update.update(
                CatalogState(selectedTypes = setOf(CatalogFilterType.RECIPES), filterType = CatalogFilterType.RECIPES, sources = setOf(CatalogSearchSource.MINE)),
                CatalogEvent.Ui.OpenFilters,
            ).state,
        )
        val typed = requireNotNull(update.update(opened, CatalogEvent.Ui.NutritionInputChanged(CatalogNutritionField.MAX_CALORIES, "400")).state)
        assertEquals("Выбрано: 3", mapper.map(typed).filterSummaryLabel)

        val reset = update.update(typed, CatalogEvent.Ui.ClearNutritionFilters)
        val resetState = requireNotNull(reset.state)

        assertEquals(emptySet(), resetState.selectedTypes)
        assertEquals(emptySet(), resetState.sources)
        assertEquals(CatalogFilterSheet.Editing(emptyMap()), resetState.filterSheet)
        assertTrue(reset.commands.any { it is CatalogCommand.SearchOnline })
        assertNull(mapper.map(resetState).filterSummaryLabel)
    }
}
