package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.catalog.v1.CreateProductRequest
import com.budgetntr.proto.catalog.v1.ProductItemProto
import com.budgetntr.proto.catalog.v1.SearchProductsRequest
import com.budgetntr.proto.catalog.v1.UpdateProductRequest
import com.budgetntr.proto.recipe.v1.CreateRecipeRequest
import com.budgetntr.proto.recipe.v1.RecipeCatalogDtoProto
import com.budgetntr.proto.recipe.v1.SearchRecipesRequest
import com.budgetntr.proto.recipe.v1.UpdateRecipeRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DietTagsMarshallingTest {

    private val tags = listOf("VEGAN", "GLUTEN_FREE")

    @Test
    fun productMessagesKeepTags() {
        val item = ProductItemMarshallerHelper.toByteArray(ProductItemProto(id = "p", tags = tags))
        assertEquals(tags, ProductItemMarshallerHelper.fromByteArray(item).tags)

        val search = SearchProductsRequestMarshaller.parse(
            SearchProductsRequestMarshaller.stream(SearchProductsRequest(tags = tags)),
        )
        assertEquals(tags, search.tags)

        val create = CreateProductRequestMarshaller.parse(
            CreateProductRequestMarshaller.stream(CreateProductRequest(name = "Тофу", tags = tags)),
        )
        assertEquals(tags, create.tags)
    }

    @Test
    fun emptyTagSelectionIsSentButAbsentOneStaysAbsent() {
        val cleared = UpdateProductRequestMarshaller.parse(
            UpdateProductRequestMarshaller.stream(UpdateProductRequest(productId = "p", tagSelection = emptyList())),
        )
        val untouched = UpdateProductRequestMarshaller.parse(
            UpdateProductRequestMarshaller.stream(UpdateProductRequest(productId = "p")),
        )

        assertEquals(emptyList<String>(), cleared.tagSelection)
        assertNull(untouched.tagSelection)
    }

    @Test
    fun recipeMessagesKeepTags() {
        val recipe = RecipeCatalogWireCodec.recipeFromBytes(
            RecipeCatalogWireCodec.recipeToBytes(RecipeCatalogDtoProto(id = "r", tags = tags)),
        )
        assertEquals(tags, recipe.tags)

        val search = SearchRecipesRequestMarshaller.parse(
            SearchRecipesRequestMarshaller.stream(SearchRecipesRequest(tags = tags)),
        )
        assertEquals(tags, search.tags)

        val create = CreateRecipeRequestMarshaller.parse(
            CreateRecipeRequestMarshaller.stream(CreateRecipeRequest(title = "Боул", tags = tags)),
        )
        assertEquals(tags, create.tags)

        val update = UpdateRecipeRequestMarshaller.parse(
            UpdateRecipeRequestMarshaller.stream(UpdateRecipeRequest(recipeId = "r", tagSelection = tags)),
        )
        assertEquals(tags, update.tagSelection)
    }
}
