package dev.andre.nutritionist.android.ui.screens.catalog

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.andre.nutritionist.android.ui.theme.FitAssistantTheme
import dev.andre.nutritionist.presentation.catalog.CatalogCardUiModel
import dev.andre.nutritionist.presentation.catalog.CatalogEvent
import dev.andre.nutritionist.presentation.catalog.CatalogFilterSheet
import dev.andre.nutritionist.presentation.catalog.CatalogItemKind
import dev.andre.nutritionist.presentation.catalog.CatalogLaunchMode
import dev.andre.nutritionist.presentation.catalog.CatalogTab
import dev.andre.nutritionist.presentation.catalog.CatalogUiState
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
class CatalogScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @After
    fun teardown() {
        stopKoin()
    }

    @Test
    fun `type and source filters open together in one row`() {
        val current = mutableStateOf(CatalogUiState(content = CatalogUiState.Content.Empty))
        composeTestRule.setContent {
            FitAssistantTheme(darkTheme = false) {
                CatalogScreen(
                    uiState = current.value,
                    onEvent = { event ->
                        if (event == CatalogEvent.Ui.OpenFilters) {
                            current.value = current.value.copy(filterSheet = CatalogFilterSheet.Editing(emptyMap()))
                        }
                    },
                )
            }
        }

        composeTestRule.onNodeWithTag("catalog_filter_row").assertDoesNotExist()
        composeTestRule.onNodeWithTag("catalog_filters_toggle").performClick()
        composeTestRule.onNodeWithTag("catalog_filter_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("catalog_filter_products").assertIsDisplayed()
        composeTestRule.onNodeWithTag("catalog_source_MINE").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("catalog_nutrition_MIN_CALORIES").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `offline state on ALL_DISHES displays switch-to-favorites action`() {
        val captured = mutableListOf<CatalogEvent.Ui>()

        composeTestRule.setContent {
            FitAssistantTheme(darkTheme = true) {
                CatalogScreen(
                    uiState = CatalogUiState(
                        mode = CatalogLaunchMode.Browse,
                        activeTab = CatalogTab.ALL_DISHES,
                        isOnline = false,
                        content = CatalogUiState.Content.Offline,
                    ),
                    onEvent = { captured.add(it) },
                )
            }
        }

        composeTestRule.onNodeWithTag("catalog_offline_state").assertIsDisplayed()
        composeTestRule.onNodeWithTag("catalog_switch_favorites_btn")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(captured.contains(CatalogEvent.Ui.SwitchToFavoritesClicked))
    }

    @Test
    fun `success state renders recipe and product cards and dispatches clicks`() {
        val captured = mutableListOf<CatalogEvent.Ui>()
        val items = listOf(
            CatalogCardUiModel(
                id = "rec-1",
                kind = CatalogItemKind.RECIPE,
                title = "Овсяноблин с сыром",
                badgeLabel = "Готово за 15 мин",
                secondaryMetaLabel = "Завтрак",
                caloriesLabel = "220 ккал / 100г",
                priceLabel = "85 ₽",
                macrosLabel = "Б: 14г • Ж: 8г • У: 22г",
                dailyShareLabel = "11% от суточной нормы",
                isFavorite = true,
            ),
        )

        composeTestRule.setContent {
            FitAssistantTheme(darkTheme = false) {
                CatalogScreen(
                    uiState = CatalogUiState(
                        mode = CatalogLaunchMode.Browse,
                        activeTab = CatalogTab.FAVORITES,
                        isOnline = false,
                        items = items,
                        content = CatalogUiState.Content.Success,
                    ),
                    onEvent = { captured.add(it) },
                )
            }
        }

        composeTestRule.onNodeWithText("Овсяноблин с сыром").assertIsDisplayed()
        composeTestRule.onNodeWithTag("catalog_fav_rec-1").performClick()
        assertTrue(captured.contains(CatalogEvent.Ui.ToggleFavorite("rec-1", CatalogItemKind.RECIPE)))
        composeTestRule.onNodeWithTag("catalog_item_rec-1").performClick()
        assertTrue(captured.contains(CatalogEvent.Ui.ItemClicked("rec-1", CatalogItemKind.RECIPE)))
        // Свои карточки создаются из окна добавления в дневнике и планах, а не из поиска.
        composeTestRule.onNodeWithTag("catalog_create_product_btn").assertDoesNotExist()
        composeTestRule.onNodeWithTag("catalog_create_recipe_btn").assertDoesNotExist()
        composeTestRule.onNodeWithTag("catalog_filter_all").assertDoesNotExist()
    }
}
