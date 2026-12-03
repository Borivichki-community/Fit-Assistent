package dev.andre.nutritionist.domain.model

/** Доля приёма пищи в дневной норме калорий. */
fun MealType.calorieShare(): Double = when (this) {
    MealType.BREAKFAST -> 0.25
    MealType.LUNCH -> 0.35
    MealType.DINNER -> 0.30
    MealType.SNACK -> 0.10
}

fun MealType.calorieTarget(dailyCalories: Int): Int = (dailyCalories * calorieShare()).toInt().coerceAtLeast(1)
