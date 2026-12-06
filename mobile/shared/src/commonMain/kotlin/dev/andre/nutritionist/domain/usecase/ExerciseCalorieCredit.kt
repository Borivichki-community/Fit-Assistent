package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.model.GoalType
import kotlin.math.roundToInt

/**
 * Какая часть сожжённых в упражнениях калорий добавляется к норме дня.
 *
 * Расход по часам и таблицам почти всегда завышен, а при похудении смысл нормы в дефиците: если «съедать» весь расход,
 * дефицит исчезает. Поэтому при похудении засчитывается половина, при поддержании и наборе веса весь расход.
 */
object ExerciseCalorieCredit {
    private const val LOSE_WEIGHT_SHARE = 0.5

    fun share(goal: GoalType?): Double = when (goal) {
        GoalType.LOSE_WEIGHT -> LOSE_WEIGHT_SHARE
        GoalType.MAINTAIN, GoalType.GAIN_WEIGHT, GoalType.UNKNOWN, null -> 1.0
    }

    /** Калории, которые добавляются к норме; отрицательных значений не бывает. */
    fun credited(burnedCalories: Int, goal: GoalType?): Int =
        (burnedCalories.coerceAtLeast(0) * share(goal)).roundToInt()
}
