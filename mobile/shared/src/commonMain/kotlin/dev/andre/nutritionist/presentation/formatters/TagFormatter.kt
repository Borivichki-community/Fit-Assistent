package dev.andre.nutritionist.presentation.formatters

import dev.andre.nutritionist.domain.calculator.NutritionTagRules
import dev.andre.nutritionist.domain.model.CustomTag
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.ExtraTags
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.NutritionTag

/** Вычисляемая отметка в редакторе: [isShown] — остаётся ли она на карточке. */
data class AutoTagOption(val tag: NutritionTag, val title: String, val isShown: Boolean)

/** Редактор своих хэштегов и вычисляемых отметок карточки. */
data class TagEditorUiModel(
    val custom: List<String>,
    val auto: List<AutoTagOption>,
    val input: String,
    val canAdd: Boolean,
    val hint: String,
)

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

    /** Подписи карточки: отметки автора, его хэштеги, затем вычисленные и не убранные им. */
    fun labels(
        dietTags: Set<DietTag>,
        nutrition: NutritionFacts,
        cookingTimeMinutes: Int = 0,
        extra: ExtraTags = ExtraTags.NONE,
    ): List<String> = dietTags.sorted().map { title(it) } +
        extra.custom.map { CustomTag.PREFIX + it } +
        NutritionTagRules.tagsFor(nutrition, cookingTimeMinutes).filter { it !in extra.hidden }.map { title(it) }

    fun editor(
        extra: ExtraTags,
        input: String,
        nutrition: NutritionFacts,
        cookingTimeMinutes: Int = 0,
    ): TagEditorUiModel {
        val tag = CustomTag.normalize(input)
        val isFull = extra.custom.size >= CustomTag.MAX_COUNT
        return TagEditorUiModel(
            custom = extra.custom,
            auto = NutritionTagRules.tagsFor(nutrition, cookingTimeMinutes)
                .map { AutoTagOption(it, title(it), isShown = it !in extra.hidden) },
            input = input,
            canAdd = tag != null && tag !in extra.custom && !isFull,
            hint = when {
                isFull -> "Не больше ${CustomTag.MAX_COUNT} своих хэштегов"
                input.isNotBlank() && tag == null -> "От 2 до ${CustomTag.MAX_LENGTH} букв и цифр"
                else -> "Буквы, цифры, «_» и «-»"
            },
        )
    }

    fun options(selected: Set<DietTag>): List<DietTagOption> =
        DietTag.entries.map { DietTagOption(tag = it, title = title(it), isSelected = it in selected) }
}
