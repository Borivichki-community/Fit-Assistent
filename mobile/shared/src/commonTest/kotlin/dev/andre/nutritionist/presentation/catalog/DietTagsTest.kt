package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.data.mapper.CatalogDtoMapper.toCreateProductRequest
import dev.andre.nutritionist.data.mapper.CatalogDtoMapper.toUpdateProductRequest
import dev.andre.nutritionist.data.mapper.FavoriteProductEntityMapper.toDomain
import dev.andre.nutritionist.data.mapper.FavoriteProductEntityMapper.toFavoriteEntity
import dev.andre.nutritionist.domain.calculator.NutritionTagRules
import dev.andre.nutritionist.domain.model.CatalogNutritionFilter
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.NutritionTag
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.presentation.productdetail.ProductDetailCommand
import dev.andre.nutritionist.presentation.productdetail.ProductDetailEvent
import dev.andre.nutritionist.presentation.productdetail.ProductDetailState
import dev.andre.nutritionist.presentation.productdetail.ProductDetailUiStateMapper
import dev.andre.nutritionist.presentation.productdetail.ProductDetailUpdate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DietTagsTest {

    private val product = Product(
        id = ProductId("tofu"),
        name = "Тофу",
        category = "OTHER",
        nutritionPer100g = NutritionFacts(calories = 76.0, proteins = 8.0, fats = 4.8, carbs = 1.9),
        tags = setOf(DietTag.GLUTEN_FREE, DietTag.VEGAN),
    )

    @Test
    fun `computed tags use energy shares so they do not depend on the portion`() {
        val per100g = NutritionFacts(calories = 110.0, proteins = 23.0, fats = 1.2, carbs = 0.0)
        val portion = NutritionFacts(calories = 275.0, proteins = 57.5, fats = 3.0, carbs = 0.0)
        val expected = listOf(NutritionTag.HIGH_PROTEIN, NutritionTag.LOW_CARB, NutritionTag.LOW_FAT)

        assertEquals(expected, NutritionTagRules.tagsFor(per100g))
        assertEquals(expected, NutritionTagRules.tagsFor(portion))
    }

    @Test
    fun `water gets no composition tags and only short recipes are quick`() {
        assertTrue(NutritionTagRules.tagsFor(NutritionFacts.ZERO).isEmpty())
        assertEquals(listOf(NutritionTag.QUICK), NutritionTagRules.tagsFor(NutritionFacts.ZERO, 15))
        assertTrue(NutritionTagRules.tagsFor(NutritionFacts.ZERO, 16).isEmpty())
    }

    @Test
    fun `tag codes survive the server contract and the local cache`() {
        assertEquals(listOf("VEGAN", "GLUTEN_FREE"), product.toCreateProductRequest().tags)
        assertEquals(listOf("VEGAN", "GLUTEN_FREE"), product.toUpdateProductRequest().tagSelection)
        assertEquals(product.tags, product.toFavoriteEntity().toDomain().tags)
        assertEquals(setOf(DietTag.HALAL), DietTag.fromCodes(listOf("halal", "UNKNOWN_CODE", "")))
    }

    @Test
    fun `empty result with diet tags is explained apart from an ordinary empty search`() {
        val mapper = CatalogUiStateMapper()
        val empty = CatalogState(content = CatalogState.Content.Empty)

        assertTrue(
            mapper.map(empty.copy(nutritionFilter = CatalogNutritionFilter(tags = setOf(DietTag.VEGAN)))).isEmptyWithDietTags,
        )
        assertFalse(mapper.map(empty).isEmptyWithDietTags)
    }

    @Test
    fun `catalog filter keeps chosen tags and sends them with the search`() {
        val update = CatalogUpdate()
        val opened = requireNotNull(update.update(CatalogState(), CatalogEvent.Ui.OpenFilters).state)
        val chosen = requireNotNull(
            update.update(opened, CatalogEvent.Ui.DietTagFilterToggled(DietTag.VEGAN)).state,
        )
        val applied = update.update(chosen, CatalogEvent.Ui.ApplyNutritionFilters)

        assertEquals(setOf(DietTag.VEGAN), applied.state?.nutritionFilter?.tags)
        val search = applied.commands.filterIsInstance<CatalogCommand.SearchOnline>().single()
        assertEquals(setOf(DietTag.VEGAN), search.nutrition.tags)

        val reopened = update.update(requireNotNull(applied.state), CatalogEvent.Ui.OpenFilters).state
        val sheet = assertIs<CatalogFilterSheet.Editing>(reopened?.filterSheet)
        assertTrue(sheet.tagOptions.single { it.tag == DietTag.VEGAN }.isSelected)
    }

    @Test
    fun `catalog shows only items that have every filtered tag`() {
        val state = CatalogState(
            onlineProducts = listOf(product, product.copy(id = ProductId("plain"), tags = emptySet())),
            nutritionFilter = CatalogNutritionFilter(tags = setOf(DietTag.VEGAN)),
            content = CatalogState.Content.Success,
        )

        val card = CatalogUiStateMapper().map(state).items.single()

        assertEquals("tofu", card.id)
        assertEquals(listOf("Веганское", "Без глютена"), card.tags.take(2))
    }

    @Test
    fun `author edits tags in the editor and they are saved with the product`() {
        val update = ProductDetailUpdate()
        val editable = ProductDetailState(
            isEditable = true,
            name = "Тофу",
            content = ProductDetailState.Content.Ready(),
        )

        val tagged = requireNotNull(
            update.update(editable, ProductDetailEvent.Ui.DietTagToggled(DietTag.LENTEN)).state,
        )
        val save = update.update(tagged, ProductDetailEvent.Ui.SaveClicked)

        val command = save.commands.filterIsInstance<ProductDetailCommand.Save>().single()
        assertEquals(setOf(DietTag.LENTEN), command.product.tags)
        assertEquals("Постное", ProductDetailUiStateMapper().map(tagged).tags.first())
        val readOnly = editable.copy(isEditable = false)
        assertNull(update.update(readOnly, ProductDetailEvent.Ui.DietTagToggled(DietTag.LENTEN)).state)
        assertTrue(ProductDetailUiStateMapper().map(readOnly).tagOptions.isEmpty())
    }
}
