package dev.andre.nutritionist.recipe

import com.budgetntr.proto.recipe.v1.RecipeIngredientProto
import dev.andre.nutritionist.recipe.domain.service.RecipeCatalogService
import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import dev.andre.nutritionist.recipe.persistence.entity.RecipeEntity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID

class RecipeOwnershipIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var catalog: RecipeCatalogService

    private val ingredient =
        RecipeIngredientProto
            .newBuilder()
            .setProductNameSnapshot("Творог")
            .setWeightGrams(200.0)
            .setCaloriesPer100G(120.0)
            .setProteinsPer100G(18.0)
            .setFatsPer100G(5.0)
            .setCarbsPer100G(3.0)
            .build()

    private fun save(
        id: UUID,
        author: String,
        title: String = "Сырники с творогом",
        visibility: String = "PRIVATE",
        originId: UUID? = null,
    ): RecipeEntity =
        catalog.createRecipe(
            title = title,
            description = "Завтрак",
            instructions = "Смешать и обжарить",
            visibility = visibility,
            servingsCount = 2,
            ingredients = listOf(ingredient),
            authContext = AuthContext(userId = author),
            recipeId = id,
            originId = originId,
        )

    @Test
    fun `identifier chosen by the device is kept and a copy links to the original`() {
        val originalId = UUID.randomUUID()
        save(originalId, "chef", visibility = "PUBLIC")

        val copyId = UUID.randomUUID()
        save(copyId, "reader", originId = originalId)
        save(copyId, "reader", title = "Мои сырники", originId = originalId)

        val copy = catalog.getRecipe(copyId, AuthContext(userId = "reader"))
        assertEquals("Мои сырники", copy.title)
        assertEquals(originalId, copy.originRecipe?.id)
        assertThrows(SecurityException::class.java) { save(copyId, "stranger") }
    }

    @Test
    fun `author's change takes a published recipe back and an unchanged save does not`() {
        val id = UUID.randomUUID()
        val author = "publisher-${id.toString().take(8)}"
        save(id, author)
        catalog.publishRecipe(id, "PUBLIC", AuthContext(userId = author))

        assertEquals("PUBLIC", save(id, author).visibility)
        assertEquals("PRIVATE", save(id, author, title = "Сырники без сахара").visibility)
    }
}
