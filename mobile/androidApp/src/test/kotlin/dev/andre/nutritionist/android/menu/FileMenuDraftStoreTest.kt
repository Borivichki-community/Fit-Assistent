package dev.andre.nutritionist.android.menu

import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.MenuDraft
import dev.andre.nutritionist.domain.model.MenuDraftDay
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RecipeIngredient
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class FileMenuDraftStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val dispatchers = object : CoroutineDispatchers {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
        override val unconfined: CoroutineDispatcher = Dispatchers.Unconfined
    }

    private val draft = MenuDraft(
        days = listOf(
            MenuDraftDay(
                LocalDate(2026, 12, 1),
                listOf(
                    Recipe(
                        id = RecipeId("r1"),
                        title = "Суп \"дня\"\nс гренками",
                        instructions = "Сварить",
                        servingsCount = 2,
                        totalWeightGrams = 400.0,
                        nutrition = NutritionFacts(120.0, 4.5, 3.0, 18.0),
                        mealType = MealType.DINNER,
                        ingredients = listOf(
                            RecipeIngredient(productId = ProductId("p1"), name = "Гренки", weightGrams = 30.0),
                            RecipeIngredient(name = "Вода", weightGrams = 300.0, cost = Money.fromMinor(0)),
                        ),
                        estimatedCost = Money.fromMinor(12_345),
                        createdAt = Instant.parse("2026-11-30T10:00:00Z"),
                        tags = setOf(DietTag.LENTEN),
                    ),
                ),
            ),
            MenuDraftDay(LocalDate(2026, 12, 2), emptyList()),
        ),
        ownDishIds = setOf(RecipeId("r1")),
        templateDays = listOf(2),
        targetCalories = 2_000,
        budgetRub = 350,
        query = "без свинины",
    )

    @Test
    fun savedDraftIsReadBackOnlyByItsOwner() = runTest {
        val directory = File(folder.root, "drafts")
        val me = UserId("user/../me")
        FileMenuDraftStore(directory, dispatchers).save(me, draft)

        val reopened = FileMenuDraftStore(directory, dispatchers)

        assertEquals(draft, reopened.load(me))
        assertNull(reopened.load(UserId("other")))
        reopened.clear(me)
        assertNull(reopened.load(me))
    }

    @Test
    fun damagedDraftIsDropped() = runTest {
        val directory = File(folder.root, "drafts")
        val me = UserId("me")
        val store = FileMenuDraftStore(directory, dispatchers)
        store.save(me, draft)
        requireNotNull(directory.listFiles()).single().writeText("{ broken")

        assertNull(store.load(me))
        assertEquals(0, requireNotNull(directory.listFiles()).size)
    }
}
