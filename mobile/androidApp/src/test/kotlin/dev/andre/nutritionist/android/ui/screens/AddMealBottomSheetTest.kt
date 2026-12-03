package dev.andre.nutritionist.android.ui.screens

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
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
        composeTestRule.onNodeWithText(context.getString(R.string.add_meal_action_photo)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.add_meal_action_assistant)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.add_meal_saved_food_title)).assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_meal_search_input").assertDoesNotExist()

        composeTestRule.onNodeWithTag("add_meal_open_catalog").performClick()
        composeTestRule.onNodeWithTag("add_meal_stub_ai").performClick()
        composeTestRule.onNodeWithTag("add_meal_stub_photo").performClick()
        composeTestRule.onNodeWithTag("add_meal_stub_assistant").performClick()
        composeTestRule.onNodeWithTag("add_meal_stub_saved_food").performClick()
        composeTestRule.onNodeWithTag("add_meal_close_button").performClick()

        assertTrue(capturedEvents.contains(AddMealEvent.Ui.OpenCatalogAllClicked))
        assertTrue(capturedEvents.contains(AddMealEvent.Ui.AiGenerateClicked))
        assertTrue(capturedEvents.contains(AddMealEvent.Ui.TakePhotoClicked))
        assertTrue(capturedEvents.contains(AddMealEvent.Ui.VoiceAssistantClicked))
        assertTrue(capturedEvents.contains(AddMealEvent.Ui.SavedFoodClicked))
        assertTrue(capturedEvents.contains(AddMealEvent.Ui.Dismiss))
    }
}
