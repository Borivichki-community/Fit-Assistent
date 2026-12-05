package dev.andre.nutritionist.android.ui.screens.recipedetail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.andre.nutritionist.android.ui.theme.FitAssistantTheme
import dev.andre.nutritionist.domain.model.RecipeIngredientId
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailEvent
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailUiState
import dev.andre.nutritionist.presentation.recipedetail.RecipeIngredientUiModel
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RecipeDetailScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @After
    fun teardown() {
        stopKoin()
    }

    @Test
    fun `editable recipe renders ingredients add button and save publish CTAs`() {
        val captured = mutableListOf<RecipeDetailEvent.Ui>()

        composeTestRule.setContent {
            FitAssistantTheme(darkTheme = true) {
                RecipeDetailScreen(
                    uiState = RecipeDetailUiState(
                        headerTitle = "Творожная запеканка",
                        title = "Творожная запеканка",
                        isEditable = true,
                        isPublic = false,
                        ingredients = listOf(
                            RecipeIngredientUiModel(
                                id = RecipeIngredientId("ing-1"),
                                name = "Творог 5%",
                                weightGrams = 200.0,
                                weightLabel = "200 г",
                                nutritionSummaryLabel = "242 ккал • Б 34г",
                                costLabel = "120 ₽",
                                canOpenProduct = true,
                            ),
                        ),
                        content = RecipeDetailUiState.Content.Ready(),
                    ),
                    onEvent = { captured.add(it) },
                    onBackClick = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Творог 5%").performScrollTo().performClick()
        assertTrue(captured.contains(RecipeDetailEvent.Ui.IngredientClicked(RecipeIngredientId("ing-1"))))
        composeTestRule.onNodeWithTag("recipe_add_ingredient_btn").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("recipe_add_ingredient_btn").performClick()
        assertTrue(captured.contains(RecipeDetailEvent.Ui.AddIngredientClicked))
        composeTestRule.onNodeWithTag("recipe_save_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("recipe_publish_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `new recipe created from a diary slot has a check instead of share that adds it there`() {
        val captured = mutableListOf<RecipeDetailEvent.Ui>()

        composeTestRule.setContent {
            FitAssistantTheme(darkTheme = true) {
                RecipeDetailScreen(
                    uiState = RecipeDetailUiState(
                        isCreateMode = true,
                        isEditable = true,
                        content = RecipeDetailUiState.Content.Ready(),
                    ),
                    isNewForDiary = true,
                    onEvent = { captured.add(it) },
                    onBackClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("detail_share").assertDoesNotExist()
        composeTestRule.onNodeWithTag("detail_quick_add").performClick()
        assertTrue(captured.contains(RecipeDetailEvent.Ui.AddToDiaryClicked))
    }
}
