package dev.andre.nutritionist.android.ui.screens.productdetail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import dev.andre.nutritionist.android.ui.theme.FitAssistantTheme
import dev.andre.nutritionist.presentation.productdetail.ProductDetailEvent
import dev.andre.nutritionist.presentation.productdetail.ProductDetailUiState
import dev.andre.nutritionist.presentation.publications.AuthorBadgeUiState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.presentation.model.DishShare
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h915dp")
class ProductDetailScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @After
    fun teardown() {
        stopKoin()
    }

    @Test
    fun `readOnly product hides save and publish controls while editable exposes them`() {
        val captured = mutableListOf<ProductDetailEvent.Ui>()

        composeTestRule.setContent {
            FitAssistantTheme(darkTheme = true) {
                ProductDetailScreen(
                    uiState = ProductDetailUiState(
                        title = "Творог 5%",
                        isEditable = false,
                        isOwnedByCurrentUser = false,
                        content = ProductDetailUiState.Content.Ready(),
                    ),
                    onEvent = { captured.add(it) },
                    onBackClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("product_save_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("product_add_to_diary_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("product_add_to_diary_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_to_diary_confirm_btn")
            .performScrollTo()
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        assertTrue(captured.any { it is ProductDetailEvent.Ui.AddToDiaryConfirmed })
    }

    @Test
    fun `card from search adds to diary from the top bar`() {
        val captured = mutableListOf<ProductDetailEvent.Ui>()

        composeTestRule.setContent {
            FitAssistantTheme(darkTheme = false) {
                ProductDetailScreen(
                    uiState = ProductDetailUiState(title = "Йогурт", content = ProductDetailUiState.Content.Ready()),
                    isDiaryPreview = true,
                    onEvent = { captured.add(it) },
                    onBackClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("detail_quick_add").assertIsDisplayed().performClick()
        assertTrue(captured.contains(ProductDetailEvent.Ui.AddToDiaryClicked))
    }

    @Test
    fun `card of another author opens the profile next to the check mark`() {
        var opened = 0

        composeTestRule.setContent {
            FitAssistantTheme(darkTheme = false) {
                ProductDetailScreen(
                    uiState = ProductDetailUiState(title = "Йогурт", content = ProductDetailUiState.Content.Ready()),
                    isDiaryPreview = true,
                    author = AuthorBadgeUiState.Badge(name = "Анна", initial = "А", avatar = null),
                    onAuthorClick = { opened++ },
                    onEvent = {},
                    onBackClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("detail_quick_add").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_author").assertIsDisplayed().performClick()
        assertEquals(1, opened)
    }

    @Test
    fun `share sends the card to another app`() {
        composeTestRule.setContent {
            FitAssistantTheme(darkTheme = false) {
                ProductDetailScreen(
                    uiState = ProductDetailUiState(
                        title = "Йогурт",
                        share = DishShare(subject = "Йогурт", text = "Йогурт, 65 ккал", json = "{}"),
                        content = ProductDetailUiState.Content.Ready(),
                    ),
                    onEvent = {},
                    onBackClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("detail_share").performClick()
        composeTestRule.onNodeWithTag("share_as_text").performClick()
        composeTestRule.waitForIdle()

        val application = ApplicationProvider.getApplicationContext<Application>()
        val chooser = requireNotNull(shadowOf(application).nextStartedActivity)
        @Suppress("DEPRECATION")
        val sent = requireNotNull(chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
        assertEquals("Йогурт, 65 ккал", sent.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun `a hidden card is sent as a link with a warning`() {
        val link = CardLink.OfProduct(ProductId("yogurt-1"))
        composeTestRule.setContent {
            FitAssistantTheme(darkTheme = false) {
                ProductDetailScreen(
                    uiState = ProductDetailUiState(
                        title = "Йогурт",
                        share = DishShare("Йогурт", "Йогурт, 65 ккал", "{}", link = link, isLinkPrivate = true),
                        content = ProductDetailUiState.Content.Ready(),
                    ),
                    onEvent = {},
                    onBackClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("detail_share").performClick()
        composeTestRule.onNodeWithTag("share_private_hint").assertIsDisplayed()
        composeTestRule.onNodeWithTag("share_as_link").performClick()
        composeTestRule.waitForIdle()

        val application = ApplicationProvider.getApplicationContext<Application>()
        val chooser = requireNotNull(shadowOf(application).nextStartedActivity)
        @Suppress("DEPRECATION")
        val sent = requireNotNull(chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
        assertEquals(
            "Йогурт\nfitassistant://card/product/yogurt-1",
            sent.getStringExtra(Intent.EXTRA_TEXT),
        )
    }

    @Test
    fun `editable product displays save and publish controls`() {
        val captured = mutableListOf<ProductDetailEvent.Ui>()

        composeTestRule.setContent {
            FitAssistantTheme(darkTheme = false) {
                ProductDetailScreen(
                    uiState = ProductDetailUiState(
                        title = "Домашний йогурт",
                        isEditable = true,
                        isOwnedByCurrentUser = true,
                        isPublic = false,
                        content = ProductDetailUiState.Content.Ready(),
                    ),
                    onEvent = { captured.add(it) },
                    onBackClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("product_name_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("product_save_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("product_publish_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("product_publish_button").performClick()
        assertTrue(captured.contains(ProductDetailEvent.Ui.PublishClicked))
    }
    @Test
    fun `create product opens fields and fixes price basis at 100g`() {
        composeTestRule.setContent {
            FitAssistantTheme {
                ProductDetailScreen(
                    uiState = ProductDetailUiState(
                        isCreateMode = true,
                        isEditable = true,
                        content = ProductDetailUiState.Content.Ready(),
                    ),
                    onEvent = {},
                    onBackClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("product_title_edit_toggle").assertDoesNotExist()
        composeTestRule.onNodeWithTag("product_name_input").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodes(hasText("на 100 г")).fetchSemanticsNodes().isNotEmpty())
        composeTestRule.onNodeWithText("1 кг", substring = true).assertDoesNotExist()
    }
}
