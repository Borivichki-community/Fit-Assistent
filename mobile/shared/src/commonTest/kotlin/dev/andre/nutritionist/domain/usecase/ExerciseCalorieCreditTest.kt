package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.model.GoalType
import kotlin.test.Test
import kotlin.test.assertEquals

class ExerciseCalorieCreditTest {

    @Test
    fun `losing weight credits half of the burned calories and other goals all of them`() {
        assertEquals(125, ExerciseCalorieCredit.credited(250, GoalType.LOSE_WEIGHT))
        assertEquals(250, ExerciseCalorieCredit.credited(250, GoalType.MAINTAIN))
        assertEquals(250, ExerciseCalorieCredit.credited(250, GoalType.GAIN_WEIGHT))
        assertEquals(250, ExerciseCalorieCredit.credited(250, null))
    }

    @Test
    fun `nothing negative is ever credited`() {
        assertEquals(0, ExerciseCalorieCredit.credited(-50, GoalType.MAINTAIN))
        assertEquals(0, ExerciseCalorieCredit.credited(0, GoalType.LOSE_WEIGHT))
    }
}
