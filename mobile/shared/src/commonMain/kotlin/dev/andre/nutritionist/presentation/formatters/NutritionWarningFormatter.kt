package dev.andre.nutritionist.presentation.formatters

import dev.andre.nutritionist.domain.calculator.NutritionCheck
import dev.andre.nutritionist.domain.model.NutritionFacts

/** Пометка карточки, значения которой не прошли проверку; null, когда всё сходится. */
object NutritionWarningFormatter {
    fun short(per100g: NutritionFacts, category: String = ""): String? =
        "КБЖУ не сходится".takeUnless { NutritionCheck.isConsistent(per100g, category) }

    fun full(per100g: NutritionFacts, category: String = ""): String? =
        "Проверка не пройдена: калории и БЖУ не сходятся"
            .takeUnless { NutritionCheck.isConsistent(per100g, category) }
}
