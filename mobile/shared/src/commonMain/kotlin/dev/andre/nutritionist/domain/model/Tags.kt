package dev.andre.nutritionist.domain.model

/**
 * Диетическая отметка, которую автор присваивает своему продукту или рецепту.
 * Словарь общий с сервером, поэтому код отметки совпадает с именем значения.
 */
enum class DietTag {
    VEGETARIAN,
    VEGAN,
    LENTEN,
    GLUTEN_FREE,
    LACTOSE_FREE,
    NO_ADDED_SUGAR,
    NUT_FREE,
    HALAL,
    ;

    val code: String get() = name

    companion object {
        /** Незнакомые коды пропускаются. */
        fun fromCodes(codes: Iterable<String>): Set<DietTag> =
            codes.mapNotNull { code -> entries.firstOrNull { it.code == code.trim().uppercase() } }.toSet()

        /** Строка для локальной базы. */
        fun encode(tags: Set<DietTag>): String = codes(tags).joinToString(",")

        fun decode(stored: String): Set<DietTag> = fromCodes(stored.split(','))

        /** Коды в постоянном порядке. */
        fun codes(tags: Set<DietTag>): List<String> = tags.sorted().map { it.code }
    }
}

/** Отметка, которую приложение выводит из состава и времени приготовления. */
enum class NutritionTag {
    HIGH_PROTEIN,
    LOW_CARB,
    LOW_FAT,
    QUICK,
}
