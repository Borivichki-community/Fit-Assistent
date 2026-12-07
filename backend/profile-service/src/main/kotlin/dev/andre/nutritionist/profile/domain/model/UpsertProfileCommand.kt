package dev.andre.nutritionist.profile.domain.model

import java.math.BigDecimal

data class UpsertProfileCommand(
    val userId: UserId,
    val heightCm: Int,
    val weightKg: BigDecimal,
    val gender: Gender,
    val activityLevel: ActivityLevel,
    val goalType: GoalType,
    val nutritionGoal: NutritionGoal?,
    val weeklyBudget: BigDecimal,
    val regionId: String? = null,
    /** null - возраст не передан. */
    val ageYears: Int? = null,
    val email: String? = null,
)
