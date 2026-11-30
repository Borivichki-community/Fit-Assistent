package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement

enum class AiPlanPeriod(val days: Int) { DAY(1), WEEK(7) }
enum class AiNutritionField(val label: String) {
    CALORIES("Калории"), PROTEINS("Белки, г"), FATS("Жиры, г"), CARBS("Углеводы, г"),
}

data class AiRecipePrompt(
    val mealType: MealType,
    val targetCalories: Int,
    val targetBudgetRub: Int = 350,
    val query: String = "",
    val dietaryPreference: String = "",
    val remainingNutrition: NutritionFacts = NutritionFacts.ZERO,
    val fitRemaining: Boolean = true,
    val manualNutrition: Map<AiNutritionField, String> = emptyMap(),
    val planPeriod: AiPlanPeriod? = null,
) {
    private val automaticNutrition: NutritionFacts
        get() = if (fitRemaining && remainingNutrition.calories > 0) {
            // Остаток дня делится на четыре приёма пищи, одно блюдо получает четверть.
            remainingNutrition * REMAINDER_SHARE_PER_SLOT
        } else {
            NutritionFacts(calories = targetCalories.toDouble())
        }

    private fun manualValue(field: AiNutritionField): Double? = manualNutrition[field]
        ?.trim()?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }

    val nutritionTarget: NutritionFacts
        get() = automaticNutrition.let {
            NutritionFacts(
                calories = manualValue(AiNutritionField.CALORIES) ?: it.calories,
                proteins = manualValue(AiNutritionField.PROTEINS) ?: it.proteins,
                fats = manualValue(AiNutritionField.FATS) ?: it.fats,
                carbs = manualValue(AiNutritionField.CARBS) ?: it.carbs,
            )
        }

    val hasInvalidNutrition: Boolean
        get() = manualNutrition.any { (field, input) -> input.isNotBlank() && manualValue(field) == null } ||
            nutritionTarget.calories !in 1.0..10_000.0

    companion object {
        const val NO_BUDGET_LIMIT = 0

        /** Совпадает с ограничением `excluded_titles` в recipe-ai-service. */
        const val MAX_EXCLUDED_TITLES = 50
        const val MAX_SUPPORTED_BUDGET_RUB = 10_000_000
        private const val REMAINDER_SHARE_PER_SLOT = 0.25
    }
}

data class AiRecipeState(
    val prompt: AiRecipePrompt,
    val dateEpochMs: Long,
    val content: Content = Content.Configuring,
    val excludedTitles: List<String> = emptyList(),
    /** Не null, когда блюдо генерируется для слота плана, а не для дневника. */
    val planTarget: MealPlanPlacement? = null,
) {
    sealed interface Content {
        data object Configuring : Content
        data class Generating(val phaseText: String, val progress: Float) : Content
        /** [isTemplate]: ИИ не ответил, и сервер прислал шаблонное блюдо из справочника. */
        data class Success(val recipe: Recipe, val isSaving: Boolean = false, val isTemplate: Boolean = false) : Content
        /** [templateDays]: номера дней (с единицы), для которых пришёл шаблон вместо ответа ИИ. */
        data class PlanSuccess(val days: List<List<Recipe>>, val templateDays: List<Int> = emptyList()) : Content
        data class Error(val message: String) : Content
    }
}
