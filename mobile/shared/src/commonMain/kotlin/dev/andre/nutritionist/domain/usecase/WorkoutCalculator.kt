package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.model.ExerciseSet
import kotlin.math.roundToInt

/** Калории тренировки и веса следующего занятия. */
object WorkoutCalculator {
    /** Подход с отдыхом занимает около двух минут. */
    private const val MINUTES_PER_SET = 2

    /** Шаг прибавки веса: самый маленький блин в зале — 1,25 кг с каждой стороны. */
    const val WEIGHT_STEP_KG = 2.5

    private const val MINUTES_PER_HOUR = 60.0

    /** Вес тела, если в профиле его нет. */
    const val DEFAULT_BODY_WEIGHT_KG = 70.0

    /** Калории по MET: MET × вес тела × часы. */
    fun calories(met: Double, bodyWeightKg: Double, minutes: Int): Int {
        if (met <= 0.0 || minutes <= 0) return 0
        val weight = bodyWeightKg.takeIf { it > 0.0 } ?: DEFAULT_BODY_WEIGHT_KG
        return (met * weight * minutes / MINUTES_PER_HOUR).roundToInt()
    }

    /**
     * Активные калории по шагам, когда Health Connect их не дал (датчик телефона считает только шаги):
     * около 0,0005 ккал на шаг и килограмм веса — 10 000 шагов при 70 кг дают около 350 ккал.
     */
    fun stepsCalories(steps: Long, bodyWeightKg: Double): Int {
        if (steps <= 0L) return 0
        val weight = bodyWeightKg.takeIf { it > 0.0 } ?: DEFAULT_BODY_WEIGHT_KG
        return (steps * weight * KCAL_PER_STEP_PER_KG).roundToInt()
    }

    private const val KCAL_PER_STEP_PER_KG = 0.0005

    /** Длительность силового упражнения по числу подходов. */
    fun minutesFor(sets: List<ExerciseSet>): Int = sets.size * MINUTES_PER_SET

    /**
     * Подходы следующей тренировки по прошлой: если все повторы сделаны, вес растёт на [WEIGHT_STEP_KG],
     * иначе остаётся прежним. Упражнение с весом тела прибавляет повтор. Пустой список — прошлой тренировки нет.
     */
    fun nextSets(previous: List<ExerciseSet>, targetReps: Int): List<ExerciseSet> {
        if (previous.isEmpty()) return emptyList()
        val goal = targetReps.takeIf { it > 0 } ?: previous.maxOf { it.reps }
        val completed = previous.all { it.reps >= goal }
        return previous.map { set ->
            when {
                !completed -> set.copy(reps = goal)
                set.weightKg > 0.0 -> set.copy(reps = goal, weightKg = set.weightKg + WEIGHT_STEP_KG)
                else -> set.copy(reps = set.reps + 1)
            }
        }
    }
}
