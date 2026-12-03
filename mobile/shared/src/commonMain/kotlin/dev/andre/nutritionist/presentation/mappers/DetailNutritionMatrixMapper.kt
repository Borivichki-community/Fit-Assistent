package dev.andre.nutritionist.presentation.mappers

import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.NutritionGoal
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter
import dev.andre.nutritionist.presentation.model.DetailNutritionMatrixUiModel
import kotlin.math.roundToInt

object DetailNutritionMatrixMapper {

    fun defaultGoalForCalories(targetCalories: Int): NutritionGoal {
        val safeCalories = targetCalories.coerceAtLeast(1)
        return NutritionGoal(
            targetCalories = safeCalories,
            targetProteinsGrams = ((safeCalories * 0.27) / 4.0).roundToInt().toDouble().coerceAtLeast(1.0),
            targetFatsGrams = ((safeCalories * 0.30) / 9.0).roundToInt().toDouble().coerceAtLeast(1.0),
            targetCarbsGrams = ((safeCalories * 0.43) / 4.0).roundToInt().toDouble().coerceAtLeast(1.0),
        )
    }

    fun build(
        portion: NutritionFacts,
        goal: NutritionGoal,
    ): DetailNutritionMatrixUiModel {
        val targetCal = goal.targetCalories.coerceAtLeast(1)
        val targetProt = goal.targetProteinsGrams.takeIf { it > 0.0 }
            ?: defaultGoalForCalories(targetCal).targetProteinsGrams
        val targetFats = goal.targetFatsGrams.takeIf { it > 0.0 }
            ?: defaultGoalForCalories(targetCal).targetFatsGrams
        val targetCarbs = goal.targetCarbsGrams.takeIf { it > 0.0 }
            ?: defaultGoalForCalories(targetCal).targetCarbsGrams

        val calRatio = (portion.calories / targetCal.toDouble()).coerceAtLeast(0.0)
        val protRatio = (portion.proteins / targetProt).coerceAtLeast(0.0)
        val fatRatio = (portion.fats / targetFats).coerceAtLeast(0.0)
        val carbRatio = (portion.carbs / targetCarbs).coerceAtLeast(0.0)

        val calPctInt = (calRatio * 100.0).roundToInt()
        val calPctDec = formatTenthPercent(calRatio * 100.0)
        val protPctDec = formatTenthPercent(protRatio * 100.0)

        return DetailNutritionMatrixUiModel(
            caloriesValue = portion.calories.roundToInt().toString(),
            caloriesShareLabel = "$calPctInt% нормы ($targetCal ккал)",
            caloriesProgress = calRatio.toFloat().coerceIn(0f, 1f),
            proteinsValue = NutritionFormatter.formatMacroValue(portion.proteins),
            proteinsGoalLabel = "Цель ${NutritionFormatter.formatMacroValue(targetProt)} г",
            proteinsProgress = protRatio.toFloat().coerceIn(0f, 1f),
            fatsValue = NutritionFormatter.formatMacroValue(portion.fats),
            fatsGoalLabel = "Цель ${NutritionFormatter.formatMacroValue(targetFats)} г",
            fatsProgress = fatRatio.toFloat().coerceIn(0f, 1f),
            carbsValue = NutritionFormatter.formatMacroValue(portion.carbs),
            carbsGoalLabel = "Цель ${NutritionFormatter.formatMacroValue(targetCarbs)} г",
            carbsProgress = carbRatio.toFloat().coerceIn(0f, 1f),
            balanceSummaryLabel = "$calPctDec% калорий, $protPctDec% белков от вашей суточной нормы",
        )
    }

    private fun formatTenthPercent(percentValue: Double): String {
        val tenths = (percentValue.coerceAtLeast(0.0) * 10.0).roundToInt()
        val whole = tenths / 10
        val frac = tenths % 10
        return if (frac == 0) "$whole" else "$whole.$frac"
    }
}
