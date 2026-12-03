package dev.andre.nutritionist.domain.calculator

import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.NutritionTag

/**
 * Единые правила вычисляемых отметок для карточек и экранов деталей.
 *
 * Пороги заданы долей энергии, поэтому результат не зависит от того, переданы значения на 100 г
 * или на порцию. Почти бескалорийные продукты (вода, специи) отметок по составу не получают.
 * Отметки о сахаре не выводятся: в данных есть только общие углеводы.
 */
object NutritionTagRules {

    private const val MIN_CALORIES = 20.0
    private const val KCAL_PER_GRAM_PROTEIN = 4.0
    private const val KCAL_PER_GRAM_CARB = 4.0
    private const val KCAL_PER_GRAM_FAT = 9.0

    /** Не менее 20 % энергии из белка. */
    private const val HIGH_PROTEIN_SHARE = 0.20
    private const val LOW_CARB_SHARE = 0.20
    private const val LOW_FAT_SHARE = 0.15
    private const val QUICK_MINUTES = 15

    fun tagsFor(nutrition: NutritionFacts, cookingTimeMinutes: Int = 0): List<NutritionTag> = buildList {
        val calories = nutrition.calories
        if (calories >= MIN_CALORIES) {
            if (nutrition.proteins * KCAL_PER_GRAM_PROTEIN / calories >= HIGH_PROTEIN_SHARE) {
                add(NutritionTag.HIGH_PROTEIN)
            }
            if (nutrition.carbs * KCAL_PER_GRAM_CARB / calories <= LOW_CARB_SHARE) add(NutritionTag.LOW_CARB)
            if (nutrition.fats * KCAL_PER_GRAM_FAT / calories <= LOW_FAT_SHARE) add(NutritionTag.LOW_FAT)
        }
        if (cookingTimeMinutes in 1..QUICK_MINUTES) add(NutritionTag.QUICK)
    }
}
