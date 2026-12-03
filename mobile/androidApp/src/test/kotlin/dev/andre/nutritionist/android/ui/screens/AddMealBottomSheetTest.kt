package dev.andre.nutritionist.android.ui.screens

import androidx.compose.ui.test.performScrollTo
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.theme.FitAssistantTheme
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.presentation.addmeal.AddMealEvent
import dev.andre.nutritionist.presentation.addmeal.AddMealUiState
import dev.andre.nutritionist.presentation.addmeal.NewCardKind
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
class AddMealBottomSheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun teardown() {
        stopKoin()
    }

    @Test
    fun `simplified fitapp_4 sheet exposes catalog and saved food CTAs without inline search`() {
        val capturedEvents = mutableListOf<AddMealEvent.Ui>()

        composeTestRule.setContent {
            FitAssistantTheme(darkTheme = true) {
                AddMealBottomSheetContent(
                    uiState = AddMealUiState(
                        mealType = MealType.LUNCH,
                        content = AddMealUiState.Content.Ready,
                    ),
                    onEvent = { capturedEvents.add(it) },
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.add_meal_open_catalog_title)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.add_meal_action_ai)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.add_meal_action_create_recipe)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.add_meal_action_create_product)).assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_meal_generate_fan").assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.add_meal_saved_food_title)).assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_meal_search_input").assertDoesNotExist()

        composeTestRule.onNodeWithTag("add_meal_open_catalog").performClick()
        composeTestRule.onNodeWithTag("add_meal_stub_ai").performClick()
        // Генерация раскрывается веером; пока работает только текст.
        composeTestRule.onNodeWithTag("add_meal_generate_camera").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("add_meal_generate_voice").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("add_meal_generate_text").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("add_meal_create_recipe").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("add_meal_create_product").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("add_meal_stub_saved_food").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("add_meal_close_button").performScrollTo().performClick()

        assertTrue(capturedEvents.contains(AddMealEvent.Ui.OpenCatalogAllClicked))
        assertTrue(capturedEvents.contains(AddMealEvent.Ui.AiGenerateClicked))
        assertTrue(capturedEvents.contains(AddMealEvent.Ui.CreateCardClicked(NewCardKind.RECIPE)))
        assertTrue(capturedEvents.contains(AddMealEvent.Ui.CreateCardClicked(NewCardKind.PRODUCT)))
        assertTrue(capturedEvents.contains(AddMealEvent.Ui.SavedFoodClicked))
        assertTrue(capturedEvents.contains(AddMealEvent.Ui.Dismiss))
    }
}
