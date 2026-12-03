package dev.andre.nutritionist.data.mapper

import dev.andre.nutritionist.data.mapper.RecipeDtoMapper.toRequest
import dev.andre.nutritionist.domain.model.GoalType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.TargetPeriod
import dev.andre.nutritionist.domain.usecase.GenerateBudgetMenuParams
import kotlin.test.Test
import kotlin.test.assertEquals

class GenerationGoalMapperTest {

    @Test
    fun `known weight goal is sent and an unknown one is left out`() {
        val params = GenerateBudgetMenuParams(TargetPeriod.DAY, 2_000.0, Money.fromRubles(500.0))

        assertEquals("GAIN_WEIGHT", params.copy(goal = GoalType.GAIN_WEIGHT).toRequest().goal)
        assertEquals("", params.copy(goal = GoalType.UNKNOWN).toRequest().goal)
        assertEquals("", params.toRequest().goal)
    }
}
