package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CatalogUpdateTest {

    private val update = CatalogUpdate()
    private val mapper = CatalogUiStateMapper()

    private fun sampleProduct(id: String = "prod-1", name: String = "Йогурт Epica"): Product = Product(
        id = ProductId(id),
        name = name,
        category = "DAIRY",
        nutritionPer100g = NutritionFacts(calories = 65.0, proteins = 4.0, fats = 1.0, carbs = 10.0),
    )

    private fun sampleRecipe(
        id: String = "rec-1",
        title: String = "Овсяноблин",
        mealType: MealType = MealType.BREAKFAST,
    ): Recipe = Recipe(
        id = RecipeId(id),
        title = title,
        mealType = mealType,
        visibility = ContentVisibility.PUBLIC,
        cookingTimeMinutes = 15,
        nutrition = NutritionFacts(calories = 220.0, proteins = 14.0, fats = 8.0, carbs = 22.0),
    )

    @Test
    fun `type and source chips combine and can be deselected`() {
        val initial = CatalogState()
        val products = requireNotNull(update.update(initial, CatalogEvent.Ui.FilterTypeSelected(CatalogFilterType.PRODUCTS)).state)
        assertEquals(CatalogFilterType.PRODUCTS, products.filterType)
        val both = requireNotNull(update.update(products, CatalogEvent.Ui.FilterTypeSelected(CatalogFilterType.RECIPES)).state)
        assertEquals(setOf(CatalogFilterType.PRODUCTS, CatalogFilterType.RECIPES), both.selectedTypes)
        assertEquals(CatalogFilterType.ALL, both.filterType)

        val mine = requireNotNull(update.update(both, CatalogEvent.Ui.SourceSelected(CatalogSearchSource.MINE)).state)
        val combined = update.update(mine, CatalogEvent.Ui.SourceSelected(CatalogSearchSource.COMMUNITY))
        val search = combined.commands.single() as CatalogCommand.SearchOnline
        assertEquals(setOf(CatalogSearchSource.MINE, CatalogSearchSource.COMMUNITY), search.sources)
        val community = requireNotNull(update.update(requireNotNull(combined.state), CatalogEvent.Ui.SourceSelected(CatalogSearchSource.MINE)).state)
        assertEquals(setOf(CatalogSearchSource.COMMUNITY), community.sources)
    }

    @Test
    fun `Catalog card lists computed tags by energy share`() {
        val recipe = sampleRecipe().copy(nutrition = NutritionFacts(220.0, 20.0, 8.0, 8.0))
        val state = CatalogState(activeTab = CatalogTab.ALL_DISHES, onlineRecipes = listOf(recipe))

        assertEquals(
            listOf("Высокий белок", "Мало углеводов", "Быстрое блюдо"),
            mapper.map(state).items.single().tags,
        )
    }

    @Test
    fun `Init offline on ALL_DISHES enters Offline state and skips SearchOnline`() {
        val initial = CatalogState(isOnline = false)
        val result = update.update(
            initial,
            CatalogEvent.Ui.Init(mode = CatalogLaunchMode.Browse, initialTab = CatalogTab.ALL_DISHES),
        )
        val nextState = requireNotNull(result.state)
        assertIs<CatalogState.Content.Offline>(nextState.content)
        assertTrue(result.commands.none { it is CatalogCommand.SearchOnline })
    }

    @Test
    fun `Switching to FAVORITES while offline displays saved items and filters locally`() {
        val favProd = sampleProduct("p-fav", "Творог 5%")
        val favRec = sampleRecipe("r-fav", "Омлет с сыром", MealType.BREAKFAST)
        val offlineAll = CatalogState(
            isOnline = false,
            activeTab = CatalogTab.ALL_DISHES,
            favoriteProducts = listOf(favProd),
            favoriteRecipes = listOf(favRec),
            favoriteProductIds = setOf(favProd.id),
            favoriteRecipeIds = setOf(favRec.id),
            content = CatalogState.Content.Offline,
        )

        val switched = update.update(offlineAll, CatalogEvent.Ui.SwitchToFavoritesClicked)
        val favState = requireNotNull(switched.state)
        assertEquals(CatalogTab.FAVORITES, favState.activeTab)
        assertIs<CatalogState.Content.Success>(favState.content)
        assertEquals(2, mapper.map(favState).items.size)

        val filtered = update.update(favState, CatalogEvent.Ui.QueryChanged("Творог"))
        val filteredUi = mapper.map(requireNotNull(filtered.state))
        assertEquals(1, filteredUi.items.size)
        assertEquals("Творог 5%", filteredUi.items.first().title)
    }

    @Test
    fun `ItemClicked navigates to editable detail from FAVORITES and read-only from ALL_DISHES`() {
        val product = sampleProduct()
        val browseAll = CatalogState(
            mode = CatalogLaunchMode.Browse,
            activeTab = CatalogTab.ALL_DISHES,
            onlineProducts = listOf(product),
            content = CatalogState.Content.Success,
        )
        val allClick = update.update(browseAll, CatalogEvent.Ui.ItemClicked(product.id.raw, CatalogItemKind.PRODUCT))
        assertEquals(
            listOf(CatalogNews.NavigateToProductDetail(product.id, isEditable = false)),
            allClick.news,
        )

        val browseFav = browseAll.copy(activeTab = CatalogTab.FAVORITES, favoriteProducts = listOf(product))
        val favClick = update.update(browseFav, CatalogEvent.Ui.ItemClicked(product.id.raw, CatalogItemKind.PRODUCT))
        assertEquals(
            listOf(CatalogNews.NavigateToProductDetail(product.id, isEditable = true)),
            favClick.news,
        )
    }

    @Test
    fun `ItemClicked in PickForDiary mode opens read-only detail for selected date and meal`() {
        val product = sampleProduct()
        val pickState = CatalogState(
            mode = CatalogLaunchMode.PickForDiary(MealType.LUNCH, 1_794_000_000_000L),
            activeTab = CatalogTab.ALL_DISHES,
            onlineProducts = listOf(product),
            averagePrices = mapOf(product.id to Money.fromMinor(8900L)),
            content = CatalogState.Content.Success,
        )
        val next = update.update(pickState, CatalogEvent.Ui.ItemClicked(product.id.raw, CatalogItemKind.PRODUCT))
        assertEquals(
            listOf(CatalogNews.NavigateToProductDetail(product.id, false, MealType.LUNCH, 1_794_000_000_000L)),
            next.news,
        )
        assertTrue(next.commands.isEmpty())
    }
}
