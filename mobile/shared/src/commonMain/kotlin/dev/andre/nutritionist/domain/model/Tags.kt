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
        fun encode(tags: Set<DietTag>, extra: ExtraTags = ExtraTags.NONE): String =
            codes(tags, extra).joinToString(",")

        fun decode(stored: String): Set<DietTag> = fromCodes(stored.split(','))

        /**
         * Коды в постоянном порядке. Свои хэштеги идут с «#», убранные вычисляемые отметки — с «-»:
         * старые версии приложения такие коды пропускают.
         */
        fun codes(tags: Set<DietTag>, extra: ExtraTags = ExtraTags.NONE): List<String> =
            tags.sorted().map { it.code } +
                extra.custom.map { CustomTag.PREFIX + it } +
                extra.hidden.sorted().map { ExtraTags.HIDDEN_PREFIX + it.name }
    }
}

/** Свой хэштег автора: слово из букв, цифр, «_» и «-», без «#». */
object CustomTag {
    const val PREFIX = "#"
    const val MAX_LENGTH = 30
    const val MAX_COUNT = 10
    private const val MIN_LENGTH = 2
    private val SPACES = Regex("\\s+")

    /** Приводит ввод к виду хэштега; null — из такого ввода хэштег не получится. */
    fun normalize(input: String): String? {
        val tag = input.trim().trimStart('#').trim().replace(SPACES, "_").lowercase()
        val fits = tag.length in MIN_LENGTH..MAX_LENGTH && tag.all { it.isLetterOrDigit() || it == '_' || it == '-' }
        return tag.takeIf { fits }
    }
}

/** Свои хэштеги карточки и вычисляемые отметки, которые автор с неё убрал. */
data class ExtraTags(
    val custom: List<String> = emptyList(),
    val hidden: Set<NutritionTag> = emptySet(),
) {
    /** null, повтор и тег сверх предела ничего не меняют. */
    fun adding(tag: String?): ExtraTags =
        if (tag == null || tag in custom || custom.size >= CustomTag.MAX_COUNT) this else copy(custom = custom + tag)

    fun removing(tag: String): ExtraTags = copy(custom = custom - tag)

    fun toggling(tag: NutritionTag): ExtraTags =
        copy(hidden = if (tag in hidden) hidden - tag else hidden + tag)

    companion object {
        const val HIDDEN_PREFIX = "-"
        val NONE = ExtraTags()

        fun fromCodes(codes: Iterable<String>): ExtraTags {
            val trimmed = codes.map { it.trim() }
            return ExtraTags(
                custom = trimmed.filter { it.startsWith(CustomTag.PREFIX) }
                    .mapNotNull(CustomTag::normalize)
                    .distinct(),
                hidden = trimmed.filter { it.startsWith(HIDDEN_PREFIX) }
                    .mapNotNull { code -> NutritionTag.entries.firstOrNull { HIDDEN_PREFIX + it.name == code } }
                    .toSet(),
            )
        }

        fun decode(stored: String): ExtraTags = fromCodes(stored.split(','))
    }
}

/** Отметка, которую приложение выводит из состава и времени приготовления. */
enum class NutritionTag {
    HIGH_PROTEIN,
    LOW_CARB,
    LOW_FAT,
    QUICK,
}
