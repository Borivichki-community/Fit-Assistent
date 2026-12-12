package dev.andre.nutritionist.android.ui.screens.mealplans

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.ui.screens.CopyDayToPlanContent
import dev.andre.nutritionist.android.ui.theme.FitAssistantTheme
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.presentation.dashboard.DiaryState
import dev.andre.nutritionist.presentation.dashboard.DiaryUiStateMapper
import dev.andre.nutritionist.presentation.mealplans.MealPlanCardUiModel
import dev.andre.nutritionist.presentation.mealplans.MealPlansEvent
import dev.andre.nutritionist.presentation.mealplans.PlanSummaryUiModel
import dev.andre.nutritionist.presentation.model.MealRecordUiModel
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import org.junit.Assert.assertEquals

/** Снимки экранов планов (build/plans-snapshots) и проверки нажатий на них. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class PlansScreensSnapshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun snapshot(name: String, dark: Boolean = true, content: @Composable () -> Unit) {
        compose.setContent {
            FitAssistantTheme(darkTheme = dark) {
                Surface(color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("build/plans-snapshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun record(id: String, meal: MealType, title: String, kcal: Double, rub: Long?, type: EntrySourceType = EntrySourceType.RECIPE) =
        MealRecordUiModel(
            id = MealRecordId(id), mealType = meal, mealTypeLabel = "", title = title, weightLabel = "", caloriesLabel = "",
            proteinsLabel = "", fatsLabel = "", carbsLabel = "", macrosLabel = "", costLabel = null,
            syncStatus = SyncStatus.SYNCED, syncStatusLabel = "", timeLabel = "",
            sourceType = type, sourceId = if (type == EntrySourceType.CUSTOM) null else "src-$id",
            nutrition = NutritionFacts(calories = kcal, proteins = kcal / 19, fats = kcal / 31, carbs = kcal / 8.8),
            cost = rub?.let { Money.fromRubles(it.toDouble()) },
        )

    private val copyDay = run {
        val zone = TimeZone.of("Europe/Moscow")
        val day = LocalDate(2026, 12, 10).atStartOfDayIn(zone).toEpochMilliseconds()
        val state = DiaryState(
            selectedDateEpochMs = day,
            isCopyDayOpen = true,
            items = listOf(
                record("1", MealType.BREAKFAST, "Овсянка на молоке", 360.0, 45),
                record("2", MealType.BREAKFAST, "Банан", 160.0, 20),
                record("3", MealType.LUNCH, "Борщ", 280.0, 90),
                record("4", MealType.LUNCH, "Гречка с курицей", 500.0, 140),
                record("5", MealType.DINNER, "Творог с ягодами", 550.0, 125),
                record("6", MealType.SNACK, "Кофе в кафе", 120.0, null, EntrySourceType.CUSTOM),
            ),
        )
        requireNotNull(DiaryUiStateMapper(nowProvider = { day }, timeZone = zone).map(state).copyDay)
    }

    @Test
    fun copyDayToPlanSheet() {
        snapshot("1_copy_day_to_plan") {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.padding(top = 24.dp)) {
                CopyDayToPlanContent(model = copyDay, onConfirm = {}, onDismiss = {})
            }
        }
        compose.onNodeWithText("1 запись без карточки не попадёт в план").assertIsDisplayed()
    }

    @Test
    fun copyDaySendsTheSuggestedTitle() {
        val confirmed = mutableListOf<String>()
        compose.setContent {
            FitAssistantTheme(darkTheme = true) { CopyDayToPlanContent(copyDay, onConfirm = { confirmed += it }, onDismiss = {}) }
        }
        compose.onNodeWithTag("copy_day_save").performClick()
        assertEquals(listOf("План на 10 декабря"), confirmed)
    }

    private val summary = PlanSummaryUiModel(
        caloriesValue = "1 850", caloriesTargetLabel = "из 2 100 ккал", macrosLabel = "98 · 60 · 210 г",
        proteinsShare = 0.21f, fatsShare = 0.29f, carbsShare = 0.5f, totalCostLabel = "420 ₽",
        budgetLabel = "бюджет 500 ₽", canAddDish = true, canActivate = true, isActive = false,
    )

    @Test
    fun planSummaryWithLabeledActions() {
        snapshot("2_plan_summary_actions") {
            Column(Modifier.padding(16.dp)) {
                PlanSummaryCard(summary, onAddDishClick = {}, onActivateClick = {}, onActionsClick = {})
                Box(Modifier.padding(top = 16.dp)) {
                    PlanSummaryCard(summary.copy(isActive = true), onAddDishClick = {}, onActivateClick = {}, onActionsClick = {})
                }
            }
        }
        compose.onNodeWithText("В дневник").assertIsDisplayed()
        compose.onNodeWithText("В дневнике").assertIsDisplayed()
    }

    @Test
    fun planSearchCards() {
        val events = mutableListOf<MealPlansEvent.Ui>()
        val plans = listOf(
            MealPlanCardUiModel(MealPlanTemplateId("dry"), "Сушка за 7 дней", "7 дней · 1 600 ккал в день · ♡ 24", canCopy = true),
            MealPlanCardUiModel(MealPlanTemplateId("power"), "Силовая база", "3 дня · упражнения", canCopy = true, isWorkout = true),
            MealPlanCardUiModel(MealPlanTemplateId("mine"), "Моя неделя", "7 дней · 2 000 ккал в день"),
        )
        snapshot("3_plan_search") { PlanSearchPanel(query = "", plans = plans, onEvent = { events += it }) }

        compose.onNodeWithText("Силовая база").performClick()
        compose.onNodeWithTag("community_plan_add_dry").performClick()
        assertEquals(
            listOf<MealPlansEvent.Ui>(
                MealPlansEvent.Ui.PlanSelected(MealPlanTemplateId("power")),
                MealPlansEvent.Ui.CopyPlanClicked(MealPlanTemplateId("dry")),
            ),
            events,
        )
    }
}
