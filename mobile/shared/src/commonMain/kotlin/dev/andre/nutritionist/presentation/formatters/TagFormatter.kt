package dev.andre.nutritionist.presentation.formatters

import dev.andre.nutritionist.domain.calculator.NutritionTagRules
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.NutritionTag

/** Вариант выбора диетической отметки в редакторе и фильтре. */
data class DietTagOption(
    val tag: DietTag,
    val title: String,
    val isSelected: Boolean,
)

object TagFormatter {

    fun title(tag: DietTag): String = when (tag) {
        DietTag.VEGETARIAN -> "Вегетарианское"
        DietTag.VEGAN -> "Веганское"
        DietTag.LENTEN -> "Постное"
        DietTag.GLUTEN_FREE -> "Без глютена"
        DietTag.LACTOSE_FREE -> "Без лактозы"
        DietTag.NO_ADDED_SUGAR -> "Без добавленного сахара"
        DietTag.NUT_FREE -> "Без орехов"
        DietTag.HALAL -> "Халяль"
    }

    fun title(tag: NutritionTag): String = when (tag) {
        NutritionTag.HIGH_PROTEIN -> "Высокий белок"
        NutritionTag.LOW_CARB -> "Мало углеводов"
        NutritionTag.LOW_FAT -> "Мало жиров"
        NutritionTag.QUICK -> "Быстрое блюдо"
    }

    /** Подписи карточки: сначала отметки автора, затем вычисленные. */
    fun labels(
        dietTags: Set<DietTag>,
        nutrition: NutritionFacts,
        cookingTimeMinutes: Int = 0,
    ): List<String> = dietTags.sorted().map { title(it) } +
        NutritionTagRules.tagsFor(nutrition, cookingTimeMinutes).map { title(it) }

    fun options(selected: Set<DietTag>): List<DietTagOption> =
        DietTag.entries.map { DietTagOption(tag = it, title = title(it), isSelected = it in selected) }
}
