package dev.andre.nutritionist.domain.calculator

import dev.andre.nutritionist.domain.model.NutritionFacts
import kotlin.math.max

/**
 * Проверка значений на 100 г. Непрошедшая проверку карточка публикуется, но получает пометку.
 * Калории должны сходиться с БЖУ (4/9/4 ккал на грамм) с допуском 25 %, но не меньше 40 ккал.
 */
object NutritionCheck {
    private const val MAX_CALORIES = 900.0

    /** Этикетки округляют каждый нутриент, поэтому сумма может чуть превышать 100 г. */
    private const val MAX_GRAMS = 101.0
    private const val MIN_TOLERANCE = 40.0
    private const val TOLERANCE_SHARE = 0.25
    private const val PROTEIN_ENERGY = 4.0
    private const val FAT_ENERGY = 9.0
    private const val CARB_ENERGY = 4.0
    private const val ALCOHOL_ENERGY = 7.0

    /** Пустая карточка не отмечается: проверять в ней нечего. */
    fun isConsistent(per100g: NutritionFacts, category: String = ""): Boolean {
        val macros = per100g.proteins + per100g.fats + per100g.carbs
        if (per100g.calories == 0.0 && macros == 0.0) return true
        if (per100g.calories > MAX_CALORIES || macros > MAX_GRAMS) return false
        val estimated = per100g.proteins * PROTEIN_ENERGY + per100g.fats * FAT_ENERGY + per100g.carbs * CARB_ENERGY
        val tolerance = max(MIN_TOLERANCE, estimated * TOLERANCE_SHARE)
        // Спирт даёт энергию помимо БЖУ: у алкоголя ею может быть занято всё, что не БЖУ.
        val isAlcohol = listOf("алкогол", "alcohol").any { category.contains(it, ignoreCase = true) }
        val alcoholEnergy = if (isAlcohol) (MAX_GRAMS - macros) * ALCOHOL_ENERGY else 0.0
        return per100g.calories >= estimated - tolerance && per100g.calories <= estimated + alcoholEnergy + tolerance
    }
}
