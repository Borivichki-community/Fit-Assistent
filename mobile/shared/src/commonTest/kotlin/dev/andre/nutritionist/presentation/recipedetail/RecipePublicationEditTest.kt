package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RecipeIngredient
import dev.andre.nutritionist.domain.model.RecipeIngredientId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.pendingImageId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Своя опубликованная карточка при правке остаётся в публикациях, а изменения уходят в копию. */
class RecipePublicationEditTest {

    private val update = RecipeDetailUpdate()
    private val published = Recipe(
        id = RecipeId("soup"),
        title = "Суп",
        authorType = RecipeAuthorType.USER,
        authorId = UserId("me"),
        visibility = ContentVisibility.PUBLIC,
        nutrition = NutritionFacts(10.0, 1.0, 0.0, 1.0),
        ingredients = listOf(
            RecipeIngredient(
                id = RecipeIngredientId("water"),
                name = "Вода",
                weightGrams = 300.0,
                nutritionPer100g = NutritionFacts(10.0, 1.0, 0.0, 1.0),
            ),
        ),
    )

    private fun opened(recipe: Recipe = published): RecipeDetailState {
        val loading = RecipeDetailState(recipeId = recipe.id, isEditable = true)
        val loaded = RecipeDetailEvent.Internal.Loaded(
            recipe = recipe,
            mealRecord = null,
            ingredientUnitPrices = emptyMap(),
            currentUserId = UserId("me"),
            isFavorite = true,
            dailyTargetCalories = 2000,
            copyId = RecipeId("copy-1"),
        )
        return requireNotNull(update.update(loading, loaded).state)
    }

    private fun renamed(state: RecipeDetailState): RecipeDetailState =
        requireNotNull(update.update(state, RecipeDetailEvent.Ui.TitleChanged("Суп с рисом")).state)

    private fun assertCopy(command: RecipeDetailCommand) {
        val save = assertIs<RecipeDetailCommand.Save>(command)
        assertEquals(published.id, save.copiedFrom)
        assertEquals(RecipeId("copy-1"), save.recipe.id)
        assertEquals(published.id, save.recipe.originRecipeId)
        assertEquals(ContentVisibility.PRIVATE, save.recipe.visibility)
    }

    @Test
    fun `saving a change of own publication creates a private copy`() {
        assertCopy(update.update(renamed(opened()), RecipeDetailEvent.Ui.SaveClicked).commands.single())
    }

    @Test
    fun `leaving a changed publication saves the change into a copy`() {
        assertCopy(update.update(renamed(opened()), RecipeDetailEvent.Ui.BackRequested).commands.single())
    }

    @Test
    fun `a new photo of own publication goes to a copy`() {
        val photo = pendingImageId(byteArrayOf(1))

        assertCopy(update.update(opened(), RecipeDetailEvent.Ui.PhotoChanged(photo)).commands.single())
    }

    @Test
    fun `own publication can still be taken back and explains the copy`() {
        val state = opened()
        val ui = RecipeDetailUiStateMapper().map(state)

        assertTrue(ui.canPublish)
        assertTrue(ui.ownershipNotice.orEmpty().contains("копию"))
        assertIs<RecipeDetailCommand.Unpublish>(
            update.update(state, RecipeDetailEvent.Ui.UnpublishClicked).commands.single(),
        )
    }

    @Test
    fun `leaving right after publishing saves nothing and a later change gets a new copy`() {
        val draft = renamed(opened(published.copy(visibility = ContentVisibility.PRIVATE)))
        val after = requireNotNull(
            update.update(
                draft,
                RecipeDetailEvent.Internal.Published(
                    published.copy(title = "Суп с рисом"),
                    nextCopyId = RecipeId("copy-2"),
                ),
            ).state,
        )

        val leave = update.update(after, RecipeDetailEvent.Ui.BackRequested)
        val changed = requireNotNull(update.update(after, RecipeDetailEvent.Ui.TitleChanged("Другой суп")).state)
        val save = assertIs<RecipeDetailCommand.Save>(
            update.update(changed, RecipeDetailEvent.Ui.SaveClicked).commands.single(),
        )

        assertTrue(leave.commands.isEmpty())
        assertEquals(listOf<RecipeDetailNews>(RecipeDetailNews.Leave), leave.news)
        assertEquals(RecipeId("copy-2"), save.recipe.id)
    }
}
