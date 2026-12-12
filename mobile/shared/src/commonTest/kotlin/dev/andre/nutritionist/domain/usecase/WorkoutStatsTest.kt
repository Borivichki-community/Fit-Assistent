package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.model.ExerciseSet
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkoutStatsTest {
    private fun record(day: Int, vararg sets: ExerciseSet) = ExerciseRecord(
        id = ExerciseRecordId("r$day"),
        day = LocalDate(2026, 12, day),
        name = "Жим",
        minutes = 8,
        caloriesBurned = 50,
        cardId = ExerciseCardId("bench"),
        sets = sets.toList(),
    )

    @Test
    fun `strain grows fast at first and never passes 21`() {
        assertEquals(0.0, WorkoutStats.strain(0))
        assertEquals(13.3, WorkoutStats.strain(600))
        assertTrue(WorkoutStats.strain(5000) <= WorkoutStats.MAX_STRAIN)
        assertTrue(WorkoutStats.strain(300) > WorkoutStats.strain(600) / 2)
    }

    @Test
    fun `records take the heaviest set, the best one rep max and the biggest session`() {
        val history = listOf(
            record(1, ExerciseSet(8, 60.0), ExerciseSet(8, 60.0)),
            record(5, ExerciseSet(5, 70.0)),
        )
        val records = requireNotNull(WorkoutStats.records(history))
        assertEquals(70.0, records.bestWeightKg)
        assertEquals(70.0 * (1 + 5 / 30.0), records.estimatedOneRepMaxKg, 0.001)
        assertEquals(960.0, records.bestVolumeKg)
        assertEquals(2, records.sessions)
        assertNull(WorkoutStats.records(emptyList()))
    }

    @Test
    fun `a heavier set is a new record, the first workout is not`() {
        val before = WorkoutStats.records(listOf(record(1, ExerciseSet(8, 60.0))))
        assertTrue(WorkoutStats.isNewRecord(listOf(ExerciseSet(8, 62.5)), before))
        assertFalse(WorkoutStats.isNewRecord(listOf(ExerciseSet(6, 60.0)), before))
        assertFalse(WorkoutStats.isNewRecord(listOf(ExerciseSet(8, 60.0)), null))
    }
}
