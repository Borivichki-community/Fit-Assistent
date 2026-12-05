package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.asOwnCopy
import dev.andre.nutritionist.domain.model.pendingImageId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** «Моя» и публичная карточка: когда изменение создаёт копию. */
class ProductOwnershipTest {

    private val update = ProductDetailUpdate()
    private val original = Product(
        id = ProductId("yogurt"),
        name = "Йогурт",
        barcode = "460000000001",
        category = "DAIRY",
        nutritionPer100g = NutritionFacts(65.38, 3.79, 0.96, 10.62),
        authorId = UserId("author"),
    )

    /** Чужая карточка, открытая из избранного или дневника. */
    private fun opened(isEditable: Boolean = true, record: MealRecordId? = null): ProductDetailState {
        val loading = ProductDetailState(
            productId = original.id,
            isEditable = isEditable,
            mealRecordId = record,
        )
        val loaded = ProductDetailEvent.Internal.Loaded(
            product = original,
            mealRecord = null,
            currentUserId = UserId("me"),
            isFavorite = true,
            dailyTargetCalories = 2000,
            copyId = ProductId("copy-1"),
        )
        return requireNotNull(update.update(loading, loaded).state)
    }

    private fun save(state: ProductDetailState): ProductDetailCommand.Save =
        update.update(state, ProductDetailEvent.Ui.SaveClicked).commands.single() as ProductDetailCommand.Save

    @Test
    fun `saving a foreign card without changes does not create a card`() {
        val command = save(opened(record = MealRecordId("record")))

        assertFalse(command.persistDraft)
        assertNull(command.copiedFrom)
        assertEquals(original.id, command.product.id)
    }

    @Test
    fun `first change of a foreign card saves an own copy linked to it`() {
        val renamed = requireNotNull(update.update(opened(), ProductDetailEvent.Ui.NameChanged("Мой йогурт")).state)

        val command = save(renamed)

        assertTrue(command.persistDraft)
        assertEquals(original.id, command.copiedFrom)
        assertNull(command.existingProductId)
        assertEquals(ProductId("copy-1"), command.product.id)
        assertEquals(original.id, command.product.originId)
        assertEquals(UserId("me"), command.product.authorId)
        assertEquals(ContentVisibility.PRIVATE, command.product.visibility)
        assertNull(command.product.barcode)
    }

    @Test
    fun `new photo of a foreign card goes to a copy saved at once`() {
        val photo: ImageId = pendingImageId(byteArrayOf(1))

        val next = update.update(opened(), ProductDetailEvent.Ui.PhotoChanged(photo))

        val command = next.commands.single() as ProductDetailCommand.Save
        assertEquals(original.id, command.copiedFrom)
        assertEquals(photo, command.product.imageId)
    }

    @Test
    fun `saved copy is shown as own card without the system badge`() {
        val system = opened().copy(isVerified = true)
        val copy = original.asOwnCopy(ProductId("copy-1"), UserId("me"))

        val saved = requireNotNull(
            update.update(system, ProductDetailEvent.Internal.Saved(copy, null, copiedFrom = original.id)).state,
        )
        val ui = ProductDetailUiStateMapper().map(saved)

        assertFalse(ui.isVerified)
        assertTrue(ui.isOwnedByCurrentUser)
        assertNull(ui.ownershipNotice)
    }

    @Test
    fun `foreign card opened from search stays read only and offers a copy`() {
        val ui = ProductDetailUiStateMapper().map(opened(isEditable = false))

        assertTrue(ui.canMakeOwnCopy)
        assertNull(ui.photoTarget)
    }

    @Test
    fun `foreign card cannot be published and explains the copy`() {
        val state = opened()
        val ui = ProductDetailUiStateMapper().map(state)

        assertFalse(ui.canPublish)
        assertTrue(ui.ownershipNotice.orEmpty().contains("копия"))
        assertTrue(update.update(state, ProductDetailEvent.Ui.PublishClicked).commands.isEmpty())
    }

    private fun publication(): ProductDetailState {
        val own = original.copy(authorId = UserId("me"), visibility = ContentVisibility.PUBLIC)
        val loading = ProductDetailState(productId = own.id, isEditable = true)
        val loaded = ProductDetailEvent.Internal.Loaded(
            product = own,
            mealRecord = null,
            currentUserId = UserId("me"),
            isFavorite = true,
            dailyTargetCalories = 2000,
            copyId = ProductId("copy-1"),
        )
        return requireNotNull(update.update(loading, loaded).state)
    }

    @Test
    fun `change of own publication is saved into a private copy`() {
        val renamed = requireNotNull(update.update(publication(), ProductDetailEvent.Ui.NameChanged("Мой йогурт")).state)

        val command = save(renamed)

        assertEquals(original.id, command.copiedFrom)
        assertNull(command.existingProductId)
        assertEquals(ProductId("copy-1"), command.product.id)
        assertEquals(ContentVisibility.PRIVATE, command.product.visibility)
        assertTrue(ProductDetailUiStateMapper().map(publication()).canPublish)
    }

    @Test
    fun `leaving right after publishing creates no copy`() {
        val draft = publication().copy(visibility = ContentVisibility.PRIVATE, caloriesInput = "70")
        val published = original.copy(
            authorId = UserId("me"),
            visibility = ContentVisibility.PUBLIC,
            nutritionPer100g = NutritionFacts(70.0, 3.79, 0.96, 10.62),
        )

        val after = requireNotNull(
            update.update(draft, ProductDetailEvent.Internal.Published(published, ProductId("copy-2"))).state,
        )

        assertTrue(update.update(after, ProductDetailEvent.Ui.BackRequested).commands.isEmpty())
    }
}
