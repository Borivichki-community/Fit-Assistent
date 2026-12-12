package dev.andre.nutritionist.android.ui.screens.catalog

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.ui.components.PhotoSourceSheetContent
import dev.andre.nutritionist.android.ui.theme.FitAssistantTheme
import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.catalog.CatalogEvent
import dev.andre.nutritionist.presentation.catalog.CatalogFilterSheet
import dev.andre.nutritionist.presentation.catalog.CatalogFilterType
import dev.andre.nutritionist.presentation.catalog.CatalogMealFilter
import dev.andre.nutritionist.presentation.catalog.CatalogNutritionField
import dev.andre.nutritionist.presentation.catalog.CatalogState
import dev.andre.nutritionist.presentation.catalog.CatalogTab
import dev.andre.nutritionist.presentation.catalog.CatalogUiStateMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Снимки фильтров поиска блюд, вкладки «Мои» и общей шторки «Добавить фото» для сравнения с макетом
 * (docs/screenshots/v1.4). Шторки рисуются без окна ModalBottomSheet — содержимым на поверхности шторки.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class CatalogDesignSnapshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val me = UserId("me")

    private fun snapshot(name: String, dark: Boolean = true, content: @Composable () -> Unit) {
        compose.setContent {
            FitAssistantTheme(darkTheme = dark) {
                Surface(color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("../../docs/screenshots/v1.4").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Поверхность шторки поверх затемнённого экрана, как на телефоне. */
    @Composable
    private fun SheetFrame(content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize().padding(top = 120.dp), contentAlignment = Alignment.BottomCenter) {
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Surface(
                            shape = RoundedCornerShape(2.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.width(36.dp).height(4.dp),
                        ) {}
                    }
                    content()
                }
            }
        }
    }

    @Test
    fun recipeSearchFilters() {
        val editing = CatalogFilterSheet.Editing(
            values = mapOf(CatalogNutritionField.MAX_CALORIES to "400", CatalogNutritionField.MIN_PROTEINS to "20"),
            tags = setOf(DietTag.entries.first()),
        )
        val state = CatalogState(
            selectedTypes = setOf(CatalogFilterType.RECIPES),
            filterType = CatalogFilterType.RECIPES,
            sources = setOf(CatalogSearchSource.MINE),
            filterSheet = editing,
        )
        val ui = CatalogUiStateMapper().map(state)
        snapshot("catalog_filters") {
            SheetFrame {
                CatalogFilterSheetContent(
                    editing = editing,
                    mealFilter = CatalogMealFilter.ALL,
                    showMealFilter = false,
                    onEvent = {},
                    summaryLabel = ui.filterSummaryLabel,
                    filters = {
                        CatalogFilterStrip(
                            filterType = ui.filterType,
                            sources = ui.sources,
                            allowTypeSelection = true,
                            onEvent = {},
                        )
                    },
                )
            }
        }
    }

    @Test
    fun typeSwitchSendsExactChoice() {
        val events = mutableListOf<CatalogEvent.Ui>()
        compose.setContent {
            FitAssistantTheme(darkTheme = true) {
                CatalogFilterStrip(CatalogFilterType.ALL, emptySet(), allowTypeSelection = true, onEvent = { events += it })
            }
        }
        compose.onNodeWithTag("catalog_filter_products").performClick()
        assertEquals(listOf(CatalogEvent.Ui.FilterTypeChosen(CatalogFilterType.PRODUCTS)), events)
    }

    @Test
    fun mineTab() {
        fun recipe(id: String, title: String, kcal: Double, minutes: Int, author: UserId?) = Recipe(
            id = RecipeId(id),
            title = title,
            mealType = MealType.LUNCH,
            visibility = ContentVisibility.PRIVATE,
            cookingTimeMinutes = minutes,
            authorId = author,
            nutrition = NutritionFacts(calories = kcal, proteins = 12.0, fats = 6.0, carbs = 18.0),
        )
        val state = CatalogState(
            activeTab = CatalogTab.MINE,
            currentUserId = me,
            myRecipes = listOf(recipe("own", "Гречка с курицей", 165.0, 25, me)),
            favoriteRecipes = listOf(recipe("fav", "Сырники в духовке", 210.0, 30, UserId("chef"))),
            favoriteRecipeIds = setOf(RecipeId("fav")),
            deviceRecipes = listOf(recipe("diary", "Овсянка с ягодами", 120.0, 10, null)),
            diaryRecipeIds = setOf(RecipeId("diary")),
            content = CatalogState.Content.Success,
        )
        val ui = CatalogUiStateMapper().map(state)
        snapshot("catalog_mine_tab") { CatalogScreen(uiState = ui, onEvent = {}) }
        compose.onNodeWithTag("catalog_tab_mine").assertIsDisplayed()
        assertEquals(3, ui.items.size)
    }

    @Test
    fun photoSheetWithRemove() {
        snapshot("photo_sheet") {
            SheetFrame { PhotoSourceSheetContent(onCamera = {}, onGallery = {}, onRemove = {}, onCancel = {}) }
        }
        compose.onNodeWithTag("photo_source_remove").assertIsDisplayed()
    }

    @Test
    fun photoSheetForNewPhotoInLightTheme() {
        var gallery = false
        snapshot("photo_sheet_new_light", dark = false) {
            SheetFrame { PhotoSourceSheetContent(onCamera = {}, onGallery = { gallery = true }, onRemove = null, onCancel = {}) }
        }
        compose.onNodeWithTag("photo_source_remove").assertDoesNotExist()
        compose.onNodeWithTag("photo_source_gallery").performClick()
        assertTrue(gallery)
    }
}
