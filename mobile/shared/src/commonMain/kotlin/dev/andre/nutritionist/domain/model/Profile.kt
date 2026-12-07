package dev.andre.nutritionist.domain.model

import kotlinx.datetime.Instant

data class Profile(
    val id: ProfileId,
    val userId: UserId,
    val heightCm: Int,
    val weightKg: Double,
    val gender: Gender,
    val activityLevel: ActivityLevel,
    val goalType: GoalType,
    val nutritionGoal: NutritionGoal,
    val weeklyBudget: Double,
    val updatedAt: Instant,
    val regionId: RegionId? = null,
    /** Возраст из анкеты; null - не указан. */
    val ageYears: Int? = null,
    /** Изменения сохранены на устройстве и ещё не отправлены на сервер. */
    val isPendingSync: Boolean = false,
)