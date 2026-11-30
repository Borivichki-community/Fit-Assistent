package dev.andre.nutritionist.android.ui.screens.airecipe

import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.presentation.airecipe.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AiRecipeScreenTest {
    @get:Rule val compose = createComposeRule()
    @Test fun configuring() {
        val state = AiRecipeUiStateMapper().map(AiRecipeState(AiRecipePrompt(MealType.LUNCH,500),0L))
        compose.setContent { AiRecipeScreen(state) {} }
        compose.onNodeWithText("Пожелания и ингредиенты").assertExists()
        compose.onNodeWithText("500").assertExists()
    }
    @Test fun generating() {
        val events = mutableListOf<AiRecipeEvent.Ui>()
        compose.setContent { AiRecipeScreen(AiRecipeUiState("Обед",AiRecipeUiState.Content.Generating("Подбор",0.65f,"65%"))) { events.add(it) } }
        compose.onNodeWithText("Отменить генерацию").performClick()
        assertEquals(listOf(AiRecipeEvent.Ui.CancelClicked), events)
        compose.onNodeWithContentDescription("Подбор").assertIsDisplayed()
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "65%")).assertIsDisplayed()
    }
    @Test fun menuResultReplacesDaysRemovesDishesAndAdds() {
        val events = mutableListOf<AiRecipeEvent.Ui>()
        val content = AiRecipeUiState.Content.PlanSuccess(
            days = listOf(AiRecipeUiState.PlanDay("Пн, 30 ноября", listOf("Обед: Суп"), isRegenerating = false)),
            addLabel = "Добавить в дневник (1)",
            canAdd = true,
        )
        compose.setContent { AiRecipeScreen(AiRecipeUiState("На день", content)) { events.add(it) } }
        compose.onNodeWithText("Пн, 30 ноября").assertIsDisplayed()
        listOf("ai_plan_replace_0", "ai_plan_remove_0_0", "ai_plan_add").forEach { compose.onNodeWithTag(it).performClick() }
        assertEquals(
            listOf(
                AiRecipeEvent.Ui.PlanDayRegenerateClicked(0),
                AiRecipeEvent.Ui.PlanMealRemoved(0, 0),
                AiRecipeEvent.Ui.AddPlanToDiaryClicked,
            ),
            events,
        )
    }
    @Test fun resultActions() {
        val events = mutableListOf<AiRecipeEvent.Ui>()
        val content = AiRecipeUiState.Content.Success("Каша","","400 ккал",emptyList(),emptyList(),"","Добавить в обед",true)
        compose.setContent { AiRecipeScreen(AiRecipeUiState("Обед",content)) { events.add(it) } }
        listOf("Добавить в обед","Перегенерировать").forEach { compose.onNodeWithText(it).performClick() }
        compose.onNodeWithContentDescription("Назад").performClick()
        assertEquals(listOf(AiRecipeEvent.Ui.AddRecipeToDiaryClicked,AiRecipeEvent.Ui.RegenerateClicked,AiRecipeEvent.Ui.BackClicked),events)
    }
}
