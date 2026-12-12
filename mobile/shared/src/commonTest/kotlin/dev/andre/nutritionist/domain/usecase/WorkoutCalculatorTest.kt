package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.model.ExerciseSet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WorkoutCalculatorTest {

    @Test
    fun `calories follow met, body weight and time`() {
        // Бег: MET 9,8 × 70 кг × 0,5 ч ≈ 343 ккал.
        assertEquals(343, WorkoutCalculator.calories(9.8, 70.0, 30))
        assertEquals(0, WorkoutCalculator.calories(9.8, 70.0, 0))
        assertEquals(WorkoutCalculator.calories(5.0, WorkoutCalculator.DEFAULT_BODY_WEIGHT_KG, 20), WorkoutCalculator.calories(5.0, 0.0, 20))
    }

    @Test
    fun `all reps done adds weight, a missed rep keeps it`() {
        val done = listOf(ExerciseSet(8, 60.0), ExerciseSet(8, 60.0))
        assertEquals(listOf(ExerciseSet(8, 62.5), ExerciseSet(8, 62.5)), WorkoutCalculator.nextSets(done, targetReps = 8))

        val missed = listOf(ExerciseSet(8, 60.0), ExerciseSet(6, 60.0))
        assertEquals(listOf(ExerciseSet(8, 60.0), ExerciseSet(8, 60.0)), WorkoutCalculator.nextSets(missed, targetReps = 8))
    }

    @Test
    fun `body weight exercise adds a rep and no history gives nothing`() {
        assertEquals(listOf(ExerciseSet(16, 0.0)), WorkoutCalculator.nextSets(listOf(ExerciseSet(15, 0.0)), targetReps = 15))
        assertTrue(WorkoutCalculator.nextSets(emptyList(), targetReps = 10).isEmpty())
    }

    @Test
    fun `steps give active calories by body weight`() {
        // 2114 шагов при 80 кг: 2114 × 80 × 0,0005 ≈ 85 ккал.
        assertEquals(85, WorkoutCalculator.stepsCalories(2114, 80.0))
        assertEquals(74, WorkoutCalculator.stepsCalories(2114, 0.0))
        assertEquals(0, WorkoutCalculator.stepsCalories(0, 80.0))
    }
}
