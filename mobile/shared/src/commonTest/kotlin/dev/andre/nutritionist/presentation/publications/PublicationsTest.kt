package dev.andre.nutritionist.presentation.publications

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.usecase.CopyFromAuthorUseCase
import dev.andre.nutritionist.domain.usecase.GetPublicationsUseCase
import dev.andre.nutritionist.domain.usecase.Publications
import dev.andre.nutritionist.fake.FakeCatalogRepository
import dev.andre.nutritionist.fake.FakeRecipeCatalogRepository
import dev.andre.nutritionist.fake.FakeRecipeRepository
import dev.andre.nutritionist.fake.FakeSocialRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PublicationsTest {

    private val author = UserId("author")
    private val published = recipe("published", ContentVisibility.PUBLIC)
    private val publications = Publications(recipes = listOf(published), products = emptyList())
    private val ref = PublicationRef.Recipe(published.id)
    private val dispatchers = TestCoroutineDispatchers()

    @Test
    fun publicationsContainOnlyPublicItemsOfTheAuthor() = runTest {
        val recipes = FakeRecipeCatalogRepository()
        recipes.saveRecipe(published)
        recipes.saveRecipe(recipe("draft", ContentVisibility.PRIVATE))

        val result = GetPublicationsUseCase(recipes, FakeCatalogRepository(), dispatchers)(author).getOrThrow()

        assertTrue(result.recipes.all { it.visibility == ContentVisibility.PUBLIC && it.authorId == author })
    }

    @Test
    fun withoutNetworkPublicationsComeFromTheDevice() = runTest {
        val recipes = FakeRecipeCatalogRepository()
        recipes.saveRecipe(published)
        recipes.saveRecipe(recipe("draft", ContentVisibility.PRIVATE))
        recipes.shouldThrow = DomainError.NetworkUnavailable("offline")
        val catalog = FakeCatalogRepository()
        val handler = MyPublicationsCommandsFlowHandler(
            GetPublicationsUseCase(recipes, catalog, dispatchers), recipes, catalog,
        )

        val event = handler.handle(flowOf(MyPublicationsCommand.Load(author))).toList().single()

        val loaded = assertIs<MyPublicationsEvent.Internal.Loaded>(event)
        assertTrue(loaded.isFromDevice)
        assertEquals(listOf(published.id), loaded.publications.recipes.map { it.id })
        // Чужому пользователю показать нечего: остаётся обычная ошибка.
        val other = handler.handle(flowOf(MyPublicationsCommand.Load(UserId("other")))).toList().single()
        assertEquals(MyPublicationsEvent.Internal.LoadFailed, other)
    }

    @Test
    fun closedProfileForbidsCopying() = runTest {
        val social = FakeSocialRepository().apply {
            profiles[author] = PublicProfile(author, "Анна", isOpen = false)
        }
        val copy = CopyFromAuthorUseCase(
            social, FakeRecipeCatalogRepository(), FakeRecipeRepository(), FakeCatalogRepository(), dispatchers,
        )

        val result = copy.recipe(author, published)

        assertIs<DomainError.Forbidden>(result.exceptionOrNull())
    }

    @Test
    fun unpublishNeedsConfirmationAndRemovesTheItem() {
        val update = MyPublicationsUpdate()
        val loaded = MyPublicationsState(content = MyPublicationsState.Content.Success(publications))
        val asked = requireNotNull(update.update(loaded, MyPublicationsEvent.Ui.UnpublishClicked(ref)).state)
        val confirmed = update.update(asked, MyPublicationsEvent.Ui.UnpublishConfirmed)

        assertEquals(MyPublicationsCommand.Unpublish(ref), confirmed.commands.single())

        val done = update.update(requireNotNull(confirmed.state), MyPublicationsEvent.Internal.Unpublished(ref)).state
        val content = assertIs<MyPublicationsState.Content.Success>(done?.content)
        assertTrue(content.publications.recipes.isEmpty())
    }

    @Test
    fun closedAuthorPageHidesCopyingAndNewSubscriptions() {
        val closed = PublicProfile(author, "Анна", isOpen = false, followersCount = 2)
        val state = AuthorPageState(
            authorId = author,
            content = AuthorPageState.Content.Success(closed, publications),
        )
        val update = AuthorPageUpdate()

        assertTrue(update.update(state, AuthorPageEvent.Ui.FollowClicked).commands.isEmpty())
        assertTrue(update.update(state, AuthorPageEvent.Ui.CopyClicked(ref)).commands.isEmpty())
        val ui = assertIs<AuthorPageUiState.Content.Success>(AuthorPageUiStateMapper().map(state).content)
        assertEquals(false, ui.canCopy)
        assertEquals(false, ui.isFollowEnabled)
        assertEquals("2 подписчика", ui.followersLabel)
    }

    @Test
    fun ownPageHasNoFollowButton() {
        val mine = PublicProfile(author, "", isOpen = true)
        val state = AuthorPageState(
            authorId = author,
            isOwnPage = true,
            content = AuthorPageState.Content.Success(mine, publications),
        )

        val ui = assertIs<AuthorPageUiState.Content.Success>(AuthorPageUiStateMapper().map(state).content)

        assertNull(ui.followLabel)
        assertEquals("Автор author", ui.name)
    }

    private fun recipe(id: String, visibility: ContentVisibility) = Recipe(
        id = RecipeId(id),
        title = id,
        authorId = author,
        visibility = visibility,
        nutrition = NutritionFacts(100.0, 5.0, 3.0, 12.0),
    )
}
