package dev.andre.nutritionist.recipe

import com.budgetntr.proto.recipe.v1.GenerateMealPlanRequest
import com.budgetntr.proto.recipe.v1.TargetNutrition
import com.budgetntr.proto.recipe.v1.TargetPeriod
import dev.andre.nutritionist.recipe.domain.model.WeightGoal
import dev.andre.nutritionist.recipe.infrastructure.grpc.mapper.toDomain
import dev.andre.nutritionist.recipe.infrastructure.llm.prompt.MealPlanPromptBuilder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper

class GoalMenuTemplatesTest {
    private val prompts = MealPlanPromptBuilder(JsonMapper.builder().build())

    private fun request(
        goal: String,
        period: TargetPeriod = TargetPeriod.TARGET_PERIOD_DAY,
    ) = GenerateMealPlanRequest
        .newBuilder()
        .setPeriod(period)
        .setTargetNutrition(TargetNutrition.newBuilder().setCalories(2000.0))
        .setMaxBudgetMinor(50_000)
        .setGoal(goal)
        .build()
        .toDomain()

    @Test
    fun `prompt carries the example of the user's goal`() {
        val lose = prompts.buildMealPlanPrompt(request("LOSE_WEIGHT"), emptyList())
        val gain = prompts.buildMealPlanPrompt(request("GAIN_WEIGHT"), emptyList())

        assertTrue(lose.contains("снижение веса") && lose.contains("омлет с овощами"))
        assertTrue(gain.contains("набор веса") && gain.contains("творог с бананом"))
        assertTrue(lose.lines().first().startsWith("Составь"))
    }

    @Test
    fun `single meal gets only its own example and unknown goal is ignored`() {
        val dinner =
            prompts.buildMealPlanPrompt(request("MAINTAIN", TargetPeriod.TARGET_PERIOD_DINNER), emptyList())

        assertTrue(dinner.contains("ужин — рыба или птица"))
        assertFalse(dinner.contains("завтрак — "))
        assertEquals(WeightGoal.MAINTAIN, request("MAINTAIN").goal)
        assertNull(request("").goal)
        assertNull(request("BULK").goal)
        assertFalse(prompts.buildMealPlanPrompt(request(""), emptyList()).contains("Образец"))
    }
}
