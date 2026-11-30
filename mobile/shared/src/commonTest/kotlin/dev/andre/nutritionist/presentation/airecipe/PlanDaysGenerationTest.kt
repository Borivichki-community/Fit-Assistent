package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

/** Генерация из плана: вместо дат — дни плана. */
class PlanDaysGenerationTest {

    private val zone = TimeZone.UTC
    private val state = AiRecipeState(
        prompt = AiRecipePrompt(MealType.LUNCH, 2000, planPeriod = AiPlanPeriod.WEEK),
        dateEpochMs = 0L,
        planDays = PlanDaysTarget(MealPlanTemplateId("plan"), startDay = 3, durationDays = 5),
    )

    @Test
    fun `period starts at the chosen day and ends with the plan`() {
        assertEquals(listOf(3, 4, 5), state.planDates(zone).map { state.dayNumberOf(it, zone) })
    }

    @Test
    fun `offered days are the days of the plan`() {
        val configuring = AiRecipeUiStateMapper(zone).map(state).content as AiRecipeUiState.Content.Configuring

        assertEquals((1..5).map { "День $it" }, configuring.dates.map { it.label })
    }
}
