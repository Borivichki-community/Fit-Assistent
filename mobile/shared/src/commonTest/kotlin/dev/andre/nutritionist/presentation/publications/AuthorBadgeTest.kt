package dev.andre.nutritionist.presentation.publications

import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.FakeSocialRepository
import dev.andre.nutritionist.presentation.productdetail.ProductDetailState
import dev.andre.nutritionist.presentation.productdetail.ProductDetailUiStateMapper
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailState
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailUiStateMapper
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AuthorBadgeTest {

    private val update = AuthorBadgeUpdate()
    private val mapper = AuthorBadgeUiStateMapper()
    private val author = UserId("author")
    private val profile = PublicProfile(
        userId = author,
        displayName = "анна",
        isOpen = true,
        avatarImageId = ImageId("photo"),
    )

    private fun bound(authorId: UserId?, state: AuthorBadgeState = AuthorBadgeState()) =
        update.update(state, AuthorBadgeEvent.Ui.Bound(authorId))

    @Test
    fun `foreign author is loaded once and shown with photo and initial`() {
        val loading = bound(author)
        val loadingState = requireNotNull(loading.state)
        assertEquals(listOf<AuthorBadgeCommand>(AuthorBadgeCommand.Load(author)), loading.commands)
        assertNull(mapper.map(loadingState).badge)

        assertEquals(emptyList(), bound(author, loadingState).commands)

        val shown = requireNotNull(update.update(loadingState, AuthorBadgeEvent.Internal.Loaded(profile)).state)
        assertEquals(
            AuthorBadgeUiState.Badge("анна", "А", PhotoRef(PhotoKind.AVATAR, ImageId("photo"))),
            mapper.map(shown).badge,
        )
        assertEquals(
            listOf<AuthorBadgeNews>(AuthorBadgeNews.OpenAuthor(author)),
            update.update(shown, AuthorBadgeEvent.Ui.Clicked).news,
        )
    }

    @Test
    fun `badge disappears without author and ignores answers about another one`() {
        val loading = requireNotNull(bound(author).state)

        val hidden = requireNotNull(bound(null, loading).state)

        assertNull(mapper.map(hidden).badge)
        assertNull(update.update(hidden, AuthorBadgeEvent.Internal.Loaded(profile)).state)
        val other = requireNotNull(bound(UserId("other"), loading).state)
        assertNull(update.update(other, AuthorBadgeEvent.Internal.Loaded(profile)).state)
        assertNull(update.update(other, AuthorBadgeEvent.Internal.Unavailable(author)).state)
        assertEquals(emptyList(), update.update(other, AuthorBadgeEvent.Ui.Clicked).news)
    }

    @Test
    fun `unreachable profile leaves the card without a badge`() = runTest {
        val repository = FakeSocialRepository().apply { errorToThrow = IllegalStateException("offline") }

        val events = AuthorBadgeCommandsFlowHandler(repository)
            .handle(flowOf(AuthorBadgeCommand.Load(author)))
            .toList()

        assertEquals(listOf<AuthorBadgeEvent>(AuthorBadgeEvent.Internal.Unavailable(author)), events)
    }

    @Test
    fun `only cards of another user name their author`() {
        val me = UserId("me")
        val products = ProductDetailUiStateMapper()
        val recipes = RecipeDetailUiStateMapper()

        val product = ProductDetailState(currentUserId = me, authorId = author)
        assertEquals(author, products.map(product).foreignAuthorId)
        assertNull(products.map(product.copy(authorId = me)).foreignAuthorId)
        assertNull(products.map(product.copy(authorId = null)).foreignAuthorId)

        val recipe = RecipeDetailState(currentUserId = me, authorId = author)
        assertEquals(author, recipes.map(recipe).foreignAuthorId)
        assertNull(recipes.map(recipe.copy(authorId = me)).foreignAuthorId)
        assertNull(recipes.map(recipe.copy(authorType = RecipeAuthorType.SYSTEM)).foreignAuthorId)
    }
}
