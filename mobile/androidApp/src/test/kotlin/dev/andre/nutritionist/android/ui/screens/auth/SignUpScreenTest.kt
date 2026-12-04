package dev.andre.nutritionist.android.ui.screens.auth

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.presentation.legal.LegalUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SignUpScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val accepted = LegalUiState(isAdult = true, acceptsTerms = true, givesConsent = true, canAccept = true)

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `signup screen renders all primary elements properly`() {
        composeTestRule.setContent {
            SignUpScreen(
                onRegisterKeycloakClick = {},
                onNavigateBack = {},
                onYandexSignUpClick = {},
            )
        }

        val titleText = context.getString(R.string.signup_title)
        val subtitleText = context.getString(R.string.signup_subtitle)
        val registerKeycloakText = context.getString(R.string.signup_register_keycloak)
        val yandexBtnText = context.getString(R.string.signup_via_yandex)
        val backBtnText = context.getString(R.string.signup_back_button)

        composeTestRule.onNodeWithText(titleText).assertIsDisplayed()
        composeTestRule.onNodeWithText(subtitleText).assertIsDisplayed()
        composeTestRule.onNodeWithText(registerKeycloakText).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(yandexBtnText).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(backBtnText).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `register keycloak click triggers callback`() {
        var registerClicked = false

        composeTestRule.setContent {
            SignUpScreen(
                legal = accepted,
                onRegisterKeycloakClick = { registerClicked = true },
                onNavigateBack = {},
                onYandexSignUpClick = {},
            )
        }

        val registerKeycloakText = context.getString(R.string.signup_register_keycloak)
        composeTestRule.onNodeWithText(registerKeycloakText).performScrollTo().performClick()

        assertTrue(registerClicked)
    }

    @Test
    fun `yandex sign up triggers callback directly`() {
        var yandexClicked = false

        composeTestRule.setContent {
            SignUpScreen(
                onRegisterKeycloakClick = {},
                onNavigateBack = {},
                legal = accepted,
                onYandexSignUpClick = { yandexClicked = true },
            )
        }

        val yandexBtnText = context.getString(R.string.signup_via_yandex)
        composeTestRule.onNodeWithText(yandexBtnText).performScrollTo().performClick()

        assertTrue(yandexClicked)
    }

    @Test
    fun `without the confirmations an account cannot be created`() {
        var registerClicked = false

        composeTestRule.setContent {
            SignUpScreen(
                onRegisterKeycloakClick = { registerClicked = true },
                onNavigateBack = {},
                onYandexSignUpClick = {},
            )
        }

        composeTestRule.onNodeWithText(context.getString(R.string.signup_register_keycloak))
            .performScrollTo()
            .assertIsNotEnabled()
            .performClick()
        composeTestRule.onNodeWithTag("legal_consent").performScrollTo().assertIsDisplayed()

        assertFalse(registerClicked)
    }

    @Test
    fun `back button triggers navigation back`() {
        var backClicked = false

        composeTestRule.setContent {
            SignUpScreen(
                onRegisterKeycloakClick = {},
                onNavigateBack = { backClicked = true },
                onYandexSignUpClick = {},
            )
        }

        val backBtnText = context.getString(R.string.signup_back_button)
        composeTestRule.onNodeWithText(backBtnText).performScrollTo().performClick()

        assertTrue(backClicked)
    }
}
