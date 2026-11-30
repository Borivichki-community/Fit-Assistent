package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.model.*
import kotlin.test.*

class AiRecipeUiStateMapperTest {
    @Test
    fun formatsServingAndSlot() {
        val state = AiRecipeState(AiRecipePrompt(MealType.DINNER,400),0L,AiRecipeState.Content.Success(Recipe(RecipeId("recipe"), "Каша", totalWeightGrams = 200.0, nutrition = NutritionFacts(200.0, 10.0, 4.0, 31.0), estimatedCost = Money.fromMinor(15000))))
        val result = assertIs<AiRecipeUiState.Content.Success>(AiRecipeUiStateMapper().map(state).content)
        assertEquals("400 ккал • 150 ₽",result.badges)
        assertEquals("Добавить в ужин",result.addLabel)
        assertEquals(1f,result.macros.sumOf { it.second.toDouble() }.toFloat(),0.001f)
        assertNull(result.notice)
    }

    @Test
    fun warnsThatResultWasBuiltWithoutAi() {
        val dish = Recipe(RecipeId("recipe"), "Шаблон", nutrition = NutritionFacts.ZERO)
        fun noticeOf(content: AiRecipeState.Content) =
            AiRecipeUiStateMapper().map(AiRecipeState(AiRecipePrompt(MealType.DINNER, 400), 0L, content)).content

        val single = assertIs<AiRecipeUiState.Content.Success>(noticeOf(AiRecipeState.Content.Success(dish, isTemplate = true)))
        val partly = assertIs<AiRecipeUiState.Content.PlanSuccess>(
            noticeOf(AiRecipeState.Content.PlanSuccess(listOf(listOf(dish), listOf(dish)), templateDays = listOf(2))),
        )

        assertContains(requireNotNull(single.notice), "ИИ сейчас недоступен")
        assertContains(requireNotNull(partly.notice), "для дней: 2")
    }
}
