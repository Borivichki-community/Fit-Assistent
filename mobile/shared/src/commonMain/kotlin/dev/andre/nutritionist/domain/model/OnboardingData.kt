package dev.andre.nutritionist.domain.model

/**
 * Иммутабельные данные сессии онбординга (регистрации) пользователя.
 */
data class OnboardingData(
    val firstName: String = "",
    val lastName: String = "",
    val heightCm: String = "",
    val weightKg: String = "",
    val age: String = "",
    val gender: Gender = Gender.MALE,
    val activityLevel: ActivityLevel = ActivityLevel.MODERATE,
    val weeklyBudget: String = "5000",
    val goalType: GoalType = GoalType.LOSE_WEIGHT,
    val regionId: RegionId? = null,
)

/**
 * Анкета, заполненная уже сохранённым профилем: при правке данные не вводятся заново.
 * Возраст берётся из профиля; у профиля, сохранённого до появления возраста, остаётся тем, что было в [base].
 */
fun Profile.toOnboardingData(base: OnboardingData = OnboardingData()): OnboardingData = base.copy(
    heightCm = heightCm.takeIf { it > 0 }?.toString() ?: base.heightCm,
    weightKg = weightKg.takeIf { it > 0.0 }?.let(::plainNumber) ?: base.weightKg,
    gender = gender,
    activityLevel = activityLevel,
    weeklyBudget = weeklyBudget.takeIf { it > 0.0 }?.let(::plainNumber) ?: base.weeklyBudget,
    goalType = goalType.takeIf { it != GoalType.UNKNOWN } ?: base.goalType,
    regionId = regionId ?: base.regionId,
    age = ageYears?.toString() ?: base.age,
)

/** 70.0 -> «70», 70.5 -> «70.5»: без экспоненты и лишнего нуля. */
private fun plainNumber(value: Double): String {
    val tenths = kotlin.math.round(value * 10).toLong()
    return if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
}
