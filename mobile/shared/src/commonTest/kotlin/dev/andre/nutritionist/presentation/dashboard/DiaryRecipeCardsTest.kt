package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RecipeIngredient
import dev.andre.nutritionist.domain.model.RecipeIngredientId
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.fake.FakeDiaryRepository
import dev.andre.nutritionist.fake.FakeRecipeCatalogRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant

class DiaryRecipeCardsTest {

    private class RecordingRecipes(
        private val onDevice: List<Recipe>,
        base: FakeRecipeCatalogRepository = FakeRecipeCatalogRepository(),
    ) : RecipeCatalogRepository by base {
        val requested = mutableListOf<RecipeId>() // mutable by design: test control

        override fun observeCachedRecipes(): Flow<List<Recipe>> = flowOf(onDevice)

        override suspend fun getRecipeById(id: RecipeId): Result<Recipe> {
            requested += id
            return Result.failure(NoSuchElementException(id.raw))
        }
    }

    private fun recipe(id: String, withIngredients: Boolean) = Recipe(
        id = RecipeId(id),
        title = id,
        authorType = RecipeAuthorType.SYSTEM,
        nutrition = NutritionFacts.ZERO,
        ingredients = if (withIngredients) {
            listOf(RecipeIngredient(RecipeIngredientId("i-$id"), ProductId("p"), "Рис", 100.0, NutritionFacts.ZERO))
        } else {
            emptyList()
        },
    )

    private fun record(id: String, recipeId: String) = MealRecord(
        id = MealRecordId(id),
        mealType = MealType.LUNCH,
        recordedAt = Instant.parse("2026-12-05T10:00:00Z"),
        sourceType = EntrySourceType.RECIPE,
        sourceId = recipeId,
        nameSnapshot = recipeId,
        weightGrams = 200.0,
        nutrition = NutritionFacts.ZERO,
    )

    private fun TestScope.handler(diary: FakeDiaryRepository, recipes: RecipeCatalogRepository) =
        DiaryCommandsFlowHandler(
            diaryRepository = diary,
            dispatchers = TestCoroutineDispatchers(StandardTestDispatcher(testScheduler)),
            recipeCatalogRepository = recipes,
            timeZone = TimeZone.UTC,
        )

    @Test
    fun `dishes of the diary without ingredients on the device are asked from the server`() = runTest {
        val diary = FakeDiaryRepository()
        diary.addEntry(record("a", "full"))
        diary.addEntry(record("b", "bare"))
        diary.addEntry(record("c", "unseen"))
        val recipes = RecordingRecipes(listOf(recipe("full", true), recipe("bare", false)))
        val day = Instant.parse("2026-12-05T00:00:00Z").toEpochMilliseconds()

        val loaded = handler(diary, recipes)
            .handle(flowOf<DiaryCommand>(DiaryCommand.ObserveDate(day, null)))
            .first { it is DiaryEvent.Internal.RecordsLoaded && it.records.size == 3 }

        assertEquals(
            setOf("bare", "unseen"),
            assertIs<DiaryEvent.Internal.RecordsLoaded>(loaded).missingRecipeCards.toSet(),
        )
    }

    @Test
    fun `keeping recipe cards fetches every asked dish`() = runTest {
        val recipes = RecordingRecipes(emptyList())

        handler(FakeDiaryRepository(), recipes)
            .handle(flowOf<DiaryCommand>(DiaryCommand.KeepRecipeCards(listOf("bare", "unseen"))))
            .toList()

        assertEquals(listOf(RecipeId("bare"), RecipeId("unseen")), recipes.requested)
    }
}
