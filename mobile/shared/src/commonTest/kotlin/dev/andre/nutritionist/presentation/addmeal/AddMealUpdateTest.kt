package dev.andre.nutritionist.presentation.addmeal

import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.presentation.catalog.CatalogTab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AddMealUpdateTest {

    private val update = AddMealUpdate()
    private val mapper = AddMealUiStateMapper()

    @Test
    fun `Open sets Ready state with target mealType and date`() {
        val next = update.update(
            AddMealState(),
            AddMealEvent.Ui.Open(
                mealType = MealType.DINNER,
                dateEpochMs = 1_794_000_000_000L,
                dailyTargetCalories = 2400,
            ),
        )
        val state = requireNotNull(next.state)
        assertEquals(MealType.DINNER, state.mealType)
        assertEquals(1_794_000_000_000L, state.selectedDateEpochMs)
        assertEquals(2400, state.dailyTargetCalories)
        assertIs<AddMealState.Content.Ready>(state.content)
        assertEquals("Вечерний приём", mapper.map(state).mealTypeTitle)
    }

    @Test
    fun `OpenCatalogAllClicked and SavedFoodClicked navigate to corresponding Catalog tabs`() {
        val opened = requireNotNull(
            update.update(
                AddMealState(),
                AddMealEvent.Ui.Open(mealType = MealType.LUNCH, dateEpochMs = 1_794_000_000_000L),
            ).state,
        )

        val catalogAll = update.update(opened, AddMealEvent.Ui.OpenCatalogAllClicked)
        assertEquals(
            listOf(
                AddMealNews.NavigateToCatalog(
                    initialTab = CatalogTab.ALL_DISHES,
                    mealType = MealType.LUNCH,
                    dateEpochMs = 1_794_000_000_000L,
                ),
            ),
            catalogAll.news,
        )

        val saved = update.update(opened, AddMealEvent.Ui.SavedFoodClicked)
        assertEquals(
            listOf(
                AddMealNews.NavigateToCatalog(
                    initialTab = CatalogTab.FAVORITES,
                    mealType = MealType.LUNCH,
                    dateEpochMs = 1_794_000_000_000L,
                ),
            ),
            saved.news,
        )
    }

    @Test
    fun `AiGenerateClicked emits NavigateToAiGenerator with meal share and Dismiss emits Dismiss`() {
        val opened = AddMealState(
            mealType = MealType.BREAKFAST,
            selectedDateEpochMs = 1_794_000_000_000L,
            dailyTargetCalories = 2000,
        )

        val ai = update.update(opened, AddMealEvent.Ui.AiGenerateClicked)
        assertEquals(
            listOf(AddMealNews.NavigateToAiGenerator(MealType.BREAKFAST, 1_794_000_000_000L, 500)),
            ai.news,
        )

        val dismiss = update.update(opened, AddMealEvent.Ui.Dismiss)
        assertEquals(listOf(AddMealNews.Dismiss), dismiss.news)

        val photo = update.update(opened, AddMealEvent.Ui.TakePhotoClicked)
        assertTrue(photo.news.isEmpty())
    }
}
