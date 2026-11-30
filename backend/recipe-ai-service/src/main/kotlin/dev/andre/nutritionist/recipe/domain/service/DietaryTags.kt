package dev.andre.nutritionist.recipe.domain.service

/**
 * Отметки карточки: диетические из общего словаря (верхний регистр), свои хэштеги автора
 * («#слово», нижний регистр) и вычисляемые отметки приложения, которые автор убрал («-КОД»).
 */
object DietaryTags {
    val allowed: Set<String> =
        setOf(
            "VEGETARIAN",
            "VEGAN",
            "LENTEN",
            "GLUTEN_FREE",
            "LACTOSE_FREE",
            "NO_ADDED_SUGAR",
            "NUT_FREE",
            "HALAL",
        )

    private val hidden: Set<String> = setOf("-HIGH_PROTEIN", "-LOW_CARB", "-LOW_FAT", "-QUICK")
    private val custom = Regex("#[\\p{L}\\p{N}_-]{2,30}")
    private const val MAX_CUSTOM = 10

    /** Приводит коды к единому виду; неизвестный код отклоняется. */
    fun parse(raw: List<String>): Set<String> {
        val codes =
            raw
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { if (it.startsWith("#")) it.lowercase() else it.uppercase() }
                .toSortedSet()
        val unknown = codes.filterNot { it in allowed || it in hidden || custom.matches(it) }
        require(unknown.isEmpty()) { "Unsupported tags: ${unknown.joinToString()}" }
        require(codes.count { it.startsWith("#") } <= MAX_CUSTOM) { "Too many own tags, the limit is $MAX_CUSTOM" }
        return codes
    }
}
