package dev.andre.nutritionist.presentation.model

data class DetailNutritionMatrixUiModel(
    val caloriesValue: String = "0",
    val caloriesShareLabel: String = "0% нормы (2000 ккал)",
    val caloriesProgress: Float = 0f,
    val proteinsValue: String = "0",
    val proteinsGoalLabel: String = "Цель 120 г",
    val proteinsProgress: Float = 0f,
    val fatsValue: String = "0",
    val fatsGoalLabel: String = "Цель 70 г",
    val fatsProgress: Float = 0f,
    val carbsValue: String = "0",
    val carbsGoalLabel: String = "Цель 250 г",
    val carbsProgress: Float = 0f,
    val balanceSummaryLabel: String = "0% калорий, 0% белков от вашей суточной нормы",
)
