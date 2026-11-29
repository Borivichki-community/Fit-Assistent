package dev.andre.nutritionist.recipe.domain.service

/** Словарь диетических отметок, которые автор может присвоить своей карточке. */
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

    /** Приводит коды к единому виду; неизвестный код отклоняется. */
    fun parse(raw: List<String>): Set<String> {
        val codes = raw.map { it.trim().uppercase() }.filter { it.isNotEmpty() }.toSortedSet()
        val unknown = codes - allowed
        require(unknown.isEmpty()) { "Unsupported tags: ${unknown.joinToString()}" }
        return codes
    }
}
