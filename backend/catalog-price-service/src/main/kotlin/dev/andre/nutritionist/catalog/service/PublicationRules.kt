package dev.andre.nutritionist.catalog.service

import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Too many cards were published by one author during the last day. */
class PublicationLimitException(
    message: String,
) : RuntimeException(message)

/**
 * What a user product must satisfy before other users can see it. The messages are shown to the author,
 * so they are written in the language of the application.
 */
object PublicationRules {
    const val DAILY_LIMIT = 20

    private const val MIN_NAME = 2
    private const val MAX_NAME = 120
    private const val MAX_CALORIES = 900.0
    private const val MAX_GRAMS = 100.0

    /** Labels round every macronutrient, so their sum may exceed 100 g slightly. */
    private const val SUM_TOLERANCE = 1.0
    private const val MIN_ENERGY_TOLERANCE = 40.0
    private const val ENERGY_TOLERANCE_SHARE = 0.25
    private const val PROTEIN_ENERGY = 4.0
    private const val FAT_ENERGY = 9.0
    private const val CARB_ENERGY = 4.0
    private const val ALCOHOL_ENERGY = 7.0

    private val invisible = Regex("[\\p{Cc}\\p{Cf}\\s]+")
    private val link = Regex("(?i)(https?://|www\\.)")
    private val markup = Regex("[<>{}\\[\\]`|\\\\]")
    private val alcoholCategory = Regex("(?iu)алкогол|alcohol")

    /** Line breaks and invisible characters turn into single spaces: a name is always one visible line. */
    fun cleanName(name: String): String = name.replace(invisible, " ").trim()

    fun requirePublishable(
        name: String,
        calories: BigDecimal,
        proteins: BigDecimal,
        fats: BigDecimal,
        carbs: BigDecimal,
        category: String = "",
    ) {
        require(name.length in MIN_NAME..MAX_NAME) { "Название для публикации: от $MIN_NAME до $MAX_NAME символов" }
        require(!link.containsMatchIn(name) && !markup.containsMatchIn(name)) {
            "Уберите из названия ссылки и служебные символы"
        }
        val macros = listOf(proteins, fats, carbs).map { it.toDouble() }
        require(macros.all { it >= 0.0 } && macros.sum() <= MAX_GRAMS + SUM_TOLERANCE) {
            "Белки, жиры и углеводы на 100 г в сумме не могут превышать 100 г"
        }
        val declared = calories.toDouble()
        require(declared in 0.0..MAX_CALORIES) { "Калорийность на 100 г должна быть от 0 до 900 ккал" }
        val (protein, fat, carb) = macros
        val estimated = protein * PROTEIN_ENERGY + fat * FAT_ENERGY + carb * CARB_ENERGY
        val tolerance = max(MIN_ENERGY_TOLERANCE, estimated * ENERGY_TOLERANCE_SHARE)
        // Спирт даёт энергию помимо БЖУ: у алкоголя ею может быть занято всё, что не БЖУ.
        val alcoholEnergy =
            if (alcoholCategory.containsMatchIn(category)) (MAX_GRAMS - macros.sum()) * ALCOHOL_ENERGY else 0.0
        require(declared >= estimated - tolerance && declared <= estimated + alcoholEnergy + tolerance) {
            "Калорийность не сходится с БЖУ: по ним около ${estimated.roundToInt()} ккал на 100 г. " +
                "Для алкоголя укажите категорию «Алкоголь»"
        }
    }
}
