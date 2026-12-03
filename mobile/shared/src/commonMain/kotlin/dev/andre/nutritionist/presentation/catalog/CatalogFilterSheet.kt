package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.model.CatalogNutritionFilter
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.presentation.formatters.DietTagOption
import dev.andre.nutritionist.presentation.formatters.TagFormatter

enum class CatalogNutritionField {
    MIN_CALORIES,
    MAX_CALORIES,
    MIN_PROTEINS,
    MAX_PROTEINS,
    MIN_FATS,
    MAX_FATS,
    MIN_CARBS,
    MAX_CARBS,
}

sealed interface CatalogFilterSheet {
    data object Closed : CatalogFilterSheet
    data class Editing(
        val values: Map<CatalogNutritionField, String>,
        val invalid: Boolean = false,
        val tags: Set<DietTag> = emptySet(),
    ) : CatalogFilterSheet {
        val tagOptions: List<DietTagOption> get() = TagFormatter.options(tags)
    }
}

internal fun CatalogNutritionFilter.toFilterInputs(): Map<CatalogNutritionField, String> = mapOf(
    CatalogNutritionField.MIN_CALORIES to minCalories?.toString().orEmpty(),
    CatalogNutritionField.MAX_CALORIES to maxCalories?.toString().orEmpty(),
    CatalogNutritionField.MIN_PROTEINS to minProteins?.toString().orEmpty(),
    CatalogNutritionField.MAX_PROTEINS to maxProteins?.toString().orEmpty(),
    CatalogNutritionField.MIN_FATS to minFats?.toString().orEmpty(),
    CatalogNutritionField.MAX_FATS to maxFats?.toString().orEmpty(),
    CatalogNutritionField.MIN_CARBS to minCarbs?.toString().orEmpty(),
    CatalogNutritionField.MAX_CARBS to maxCarbs?.toString().orEmpty(),
)

internal fun Map<CatalogNutritionField, String>.toNutritionFilterOrNull(): CatalogNutritionFilter? {
    val parsed = mapValues { (_, text) ->
        if (text.isBlank()) null
        else text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
            ?: return null
    }
    val fields = CatalogNutritionField.entries.chunked(2)
    if (fields.any { (lo, hi) ->
        val min = parsed[lo]
        val max = parsed[hi]
        min != null && max != null && min > max
    }) return null
    return CatalogNutritionFilter(
        minCalories = parsed[CatalogNutritionField.MIN_CALORIES],
        maxCalories = parsed[CatalogNutritionField.MAX_CALORIES],
        minProteins = parsed[CatalogNutritionField.MIN_PROTEINS],
        maxProteins = parsed[CatalogNutritionField.MAX_PROTEINS],
        minFats = parsed[CatalogNutritionField.MIN_FATS],
        maxFats = parsed[CatalogNutritionField.MAX_FATS],
        minCarbs = parsed[CatalogNutritionField.MIN_CARBS],
        maxCarbs = parsed[CatalogNutritionField.MAX_CARBS],
    )
}
