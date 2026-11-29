package dev.andre.nutritionist.android.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import dev.andre.nutritionist.android.ui.screens.statistics.StatisticsScreen
import dev.andre.nutritionist.android.ui.theme.FitAssistantTheme
import dev.andre.nutritionist.domain.model.StatisticsPeriod
import dev.andre.nutritionist.presentation.statistics.BudgetUi
import dev.andre.nutritionist.presentation.statistics.CalorieBarKind
import dev.andre.nutritionist.presentation.statistics.CalorieBarUi
import dev.andre.nutritionist.presentation.statistics.CalorieChartUi
import dev.andre.nutritionist.presentation.statistics.ExpensesUi
import dev.andre.nutritionist.presentation.statistics.MacroKind
import dev.andre.nutritionist.presentation.statistics.MacroRowUi
import dev.andre.nutritionist.presentation.statistics.MacrosUi
import dev.andre.nutritionist.presentation.statistics.MealSpendUi
import dev.andre.nutritionist.presentation.statistics.StatisticsDayUi
import dev.andre.nutritionist.presentation.statistics.StatisticsEvent
import dev.andre.nutritionist.presentation.statistics.StatisticsKpiUi
import dev.andre.nutritionist.presentation.statistics.StatisticsTone
import dev.andre.nutritionist.presentation.statistics.StatisticsUiState
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ru-rRU-w411dp-h915dp")
class StatisticsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<StatisticsEvent.Ui>()

    @Test
    fun showsWeekSummaryAndDispatchesPeriodAndBarChoices() {
        show(sampleState())

        // «Статистика» повторяется в нижней панели, поэтому шапка проверяется по надзаголовку.
        compose.onNodeWithText("FITAPP АНАЛИТИКА").assertIsDisplayed()
        compose.onNodeWithText("2 — 8 ноября 2026").assertIsDisplayed()
        compose.onNodeWithText("2 140").assertIsDisplayed()
        compose.onNodeWithText("В рамках лимита").assertIsDisplayed()

        compose.onNodeWithTag("statistics_period_month").performClick()
        compose.onNodeWithTag("statistics_previous").performClick()
        compose.onNodeWithTag("statistics_next").performClick()
        compose.onNodeWithContentDescription("Сб, 7 ноября: 2 450 ккал").performClick()
        compose.onNodeWithContentDescription("Уведомления").performClick()

        assertEquals(
            listOf(
                StatisticsEvent.Ui.PeriodSelected(StatisticsPeriod.MONTH),
                // Кнопка «Следующий период» неактивна на текущей неделе и событий не создаёт.
                StatisticsEvent.Ui.PreviousClicked,
                StatisticsEvent.Ui.BarSelected(LocalDate(2026, 11, 7)),
                StatisticsEvent.Ui.NotificationsClicked,
            ),
            events,
        )
    }

    @Test
    fun showsExpensesAndExpandsMacros() {
        show(sampleState())

        compose.onNodeWithTag("statistics_list").performScrollToNode(hasTestTag("statistics_macros"))
        compose.onNodeWithText("Баланс БЖУ за 7 дней").assertIsDisplayed().performClick()

        assertEquals(listOf<StatisticsEvent.Ui>(StatisticsEvent.Ui.MacrosToggled), events)
    }

    @Test
    fun offersRetryAfterAFailure() {
        show(sampleState().copy(content = StatisticsUiState.Content.Error("Не удалось загрузить статистику")))

        compose.onNodeWithText("Повторить").performClick()

        assertEquals(listOf<StatisticsEvent.Ui>(StatisticsEvent.Ui.Retry), events)
    }

    private fun show(state: StatisticsUiState) {
        compose.setContent {
            FitAssistantTheme(darkTheme = true) {
                StatisticsScreen(state = state, onEvent = { events += it }, onDestinationSelected = {})
            }
        }
    }

    private fun sampleState(): StatisticsUiState {
        val days = listOf("Пн" to 2100, "Вт" to 2300, "Ср" to 1900, "Чт" to 2400, "Пт" to 2200, "Сб" to 2450)
        val bars = days.mapIndexed { index, (label, calories) ->
            val value = if (calories == 2450) "2 450" else calories.toString()
            CalorieBarUi(
                date = LocalDate(2026, 11, 2 + index),
                label = label,
                valueLabel = value,
                heightFraction = calories / 2760f,
                kind = CalorieBarKind.DATA,
                isSelected = label == "Сб",
                description = "$label, ${2 + index} ноября: $value ккал",
            )
        } + CalorieBarUi(
            date = LocalDate(2026, 11, 8),
            label = "Вс",
            valueLabel = null,
            heightFraction = 0.4f,
            kind = CalorieBarKind.PLANNED,
            isSelected = false,
            description = "Вс, 8 ноября: день впереди",
        )
        return StatisticsUiState(
            period = StatisticsPeriod.WEEK,
            rangeLabel = "2 — 8 ноября 2026",
            isNavigationVisible = true,
            canGoBack = true,
            canGoForward = false,
            hasNotifications = true,
            content = StatisticsUiState.Content.Success(
                calorieKpi = StatisticsKpiUi("2 140", "ккал/д", "В целевом окне", StatisticsTone.GOOD),
                spendingKpi = StatisticsKpiUi("480", "₽/день", "В рамках лимита", StatisticsTone.GOOD),
                chart = CalorieChartUi(
                    title = "Калории за неделю",
                    normValue = "2 400 ккал/день",
                    planShareLabel = "92% от плана",
                    targetLineLabel = "Цель 2,4k",
                    targetFraction = 2400 / 2760f,
                    bars = bars,
                    daysInNormValue = "5 из 7",
                    isDetailsExpanded = false,
                    details = listOf(StatisticsDayUi("Сб, 7 ноября", "2 450 ккал", "520 ₽", StatisticsTone.GOOD)),
                    hasRecords = true,
                ),
                expenses = ExpensesUi(
                    title = "Расходы за неделю",
                    totalValue = "3 360 ₽",
                    deltaLabel = "-16% к прошлой",
                    deltaTone = StatisticsTone.GOOD,
                    budget = BudgetUi("Лимит бюджета: 4 000 ₽", "Осталось 640 ₽", 0.84f, StatisticsTone.GOOD),
                    meals = listOf(
                        MealSpendUi("Завтраки", "890 ₽"),
                        MealSpendUi("Обеды", "1 420 ₽"),
                        MealSpendUi("Ужины", "1 050 ₽"),
                    ),
                    unpricedNote = null,
                ),
                macros = MacrosUi(
                    title = "Баланс БЖУ за 7 дней",
                    summary = "Белки 120 г • Жиры 65 г • Углеводы 210 г",
                    isExpanded = false,
                    rows = listOf(MacroRowUi(MacroKind.PROTEINS, "Белки", "120 из 150 г в день", 0.8f)),
                ),
            ),
        )
    }
}
