package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseSet
import kotlin.math.exp
import kotlin.math.roundToInt

/** Личные рекорды упражнения по всем записанным тренировкам. */
data class PersonalRecords(
    val bestWeightKg: Double,
    /** Оценка максимума на одно повторение по формуле Эпли. */
    val estimatedOneRepMaxKg: Double,
    /** Наибольший объём за тренировку: сумма повторы × вес. */
    val bestVolumeKg: Double,
    val sessions: Int,
)

/** Нагрузка дня по шкале 0–21, рекорды, объём и нагрузка на мышцы. */
object WorkoutStats {
    const val MAX_STRAIN = 21.0

    /** Калории движения, при которых шкала проходит около двух третей: 600 ккал ≈ 13,3. */
    private const val STRAIN_KCAL_SCALE = 600.0

    private const val EPLEY_DIVISOR = 30.0

    /** Нагрузка 0–21: растёт быстро в начале и всё медленнее к максимуму, как привыкли в фитнес-браслетах. */
    fun strain(burnedKcal: Int): Double {
        if (burnedKcal <= 0) return 0.0
        val value = MAX_STRAIN * (1 - exp(-burnedKcal / STRAIN_KCAL_SCALE))
        return (value * 10).roundToInt() / 10.0
    }

    fun oneRepMax(set: ExerciseSet): Double =
        if (set.weightKg <= 0.0 || set.reps <= 0) 0.0 else set.weightKg * (1 + set.reps / EPLEY_DIVISOR)

    fun volume(sets: List<ExerciseSet>): Double = sets.sumOf { it.reps * it.weightKg }

    /** null — с подходами упражнение ещё не записывали. */
    fun records(history: List<ExerciseRecord>): PersonalRecords? {
        val withSets = history.filter { it.sets.isNotEmpty() }
        if (withSets.isEmpty()) return null
        val sets = withSets.flatMap { it.sets }
        return PersonalRecords(
            bestWeightKg = sets.maxOf { it.weightKg },
            estimatedOneRepMaxKg = sets.maxOf(::oneRepMax),
            bestVolumeKg = withSets.maxOf { volume(it.sets) },
            sessions = withSets.size,
        )
    }

    /** Новые подходы бьют рекорд веса или максимума на одно повторение. */
    fun isNewRecord(sets: List<ExerciseSet>, before: PersonalRecords?): Boolean {
        if (sets.none { it.weightKg > 0.0 }) return false
        if (before == null) return false
        return sets.maxOf { it.weightKg } > before.bestWeightKg || sets.maxOf(::oneRepMax) > before.estimatedOneRepMaxKg + 0.01
    }
}
