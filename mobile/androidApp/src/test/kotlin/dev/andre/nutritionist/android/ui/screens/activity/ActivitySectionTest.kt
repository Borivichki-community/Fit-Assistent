package dev.andre.nutritionist.android.ui.screens.activity

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.andre.nutritionist.android.ui.theme.FitAssistantTheme
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.presentation.activity.ActivityEvent
import dev.andre.nutritionist.presentation.activity.ActivityUiState
import dev.andre.nutritionist.presentation.activity.ExerciseUi
import dev.andre.nutritionist.presentation.activity.HealthUi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ru-rRU-w411dp-h915dp")
class ActivitySectionTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the section lists exercises, health data and sends the events`() {
        val events = mutableListOf<ActivityEvent.Ui>()
        val state = ActivityUiState(
            exercises = listOf(ExerciseUi(ExerciseRecordId("a"), "Бег", "30 мин · 250 ккал")),
            totalLabel = "Упражнения: сожжено 250 ккал",
            health = HealthUi.Summary("Шаги: 8 000", "Активные калории: 300 ккал", listOf("Ходьба · 40 мин")),
            instruction = "Шаг 1",
        )
        var addClicks = 0
        compose.setContent { FitAssistantTheme { ActivitySection(state, { events += it }, onAddExercise = { addClicks++ }) } }

        compose.onNodeWithText("Бег").assertIsDisplayed()
        compose.onNodeWithText("Упражнения: сожжено 250 ккал").assertIsDisplayed()
        compose.onNodeWithText("Шаги: 8 000").assertIsDisplayed()
        compose.onNodeWithTag("activity_add").performClick()
        compose.onNodeWithTag("activity_delete_a").performClick()
        compose.onNodeWithTag("activity_instruction_toggle").performClick()

        assertEquals(
            listOf(
                ActivityEvent.Ui.DeleteClicked(ExerciseRecordId("a")),
                ActivityEvent.Ui.InstructionToggled,
            ),
            events,
        )
        assertEquals(1, addClicks)
    }

    @Test
    fun `without permission the section offers to connect Health Connect and shows the instruction`() {
        val events = mutableListOf<ActivityEvent.Ui>()
        val state = ActivityUiState(
            health = HealthUi.Connect("Разрешите читать шаги", "Подключить"),
            isInstructionOpen = true,
            instruction = "1. Нажмите плюс",
        )
        compose.setContent { FitAssistantTheme { ActivitySection(state, { events += it }) } }

        compose.onNodeWithText("1. Нажмите плюс").assertIsDisplayed()
        compose.onNodeWithTag("activity_connect_health").performClick()

        assertEquals(listOf<ActivityEvent.Ui>(ActivityEvent.Ui.ConnectHealthClicked), events)
    }
}
