package dev.andre.nutritionist.domain.model

enum class CatalogSearchSource(val wireValue: Int) {
    ALL(0),
    SYSTEM(1),
    MINE(2),
    COMMUNITY(3),
}

data class CatalogNutritionFilter(
    val minCalories: Double? = null,
    val maxCalories: Double? = null,
    val minProteins: Double? = null,
    val maxProteins: Double? = null,
    val minFats: Double? = null,
    val maxFats: Double? = null,
    val minCarbs: Double? = null,
    val maxCarbs: Double? = null,
    /** Диетические отметки, которые должны быть у блюда одновременно. */
    val tags: Set<DietTag> = emptySet(),
) {
    fun matchesTags(itemTags: Set<DietTag>): Boolean = itemTags.containsAll(tags)

    fun matches(facts: NutritionFacts): Boolean =
        within(facts.calories, minCalories, maxCalories) &&
        within(facts.proteins, minProteins, maxProteins) &&
        within(facts.fats, minFats, maxFats) &&
        within(facts.carbs, minCarbs, maxCarbs)

    private fun within(value: Double, minimum: Double?, maximum: Double?): Boolean =
        (minimum == null || value >= minimum) && (maximum == null || value <= maximum)
}
