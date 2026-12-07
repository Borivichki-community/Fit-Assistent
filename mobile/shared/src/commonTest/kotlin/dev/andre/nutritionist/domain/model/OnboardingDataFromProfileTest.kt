package dev.andre.nutritionist.domain.model

import dev.andre.nutritionist.domain.mapper.toProfile
import kotlin.test.Test
import kotlin.test.assertEquals

class OnboardingDataFromProfileTest {

    private val profile = Profile(
        id = ProfileId("p"),
        userId = UserId("u"),
        heightCm = 172,
        weightKg = 65.5,
        gender = Gender.FEMALE,
        activityLevel = ActivityLevel.LIGHT,
        goalType = GoalType.MAINTAIN,
        nutritionGoal = NutritionGoal(2000, 120.0, 60.0, 250.0, 65.0),
        weeklyBudget = 4500.0,
        updatedAt = kotlinx.datetime.Instant.fromEpochSeconds(0),
        regionId = RegionId("moscow"),
    )

    @Test
    fun `a saved profile fills the survey so nothing is typed again`() {
        val data = profile.toOnboardingData(OnboardingData(firstName = "Анна", age = "30"))

        assertEquals("Анна", data.firstName)
        assertEquals("30", data.age)
        assertEquals("172", data.heightCm)
        assertEquals("65.5", data.weightKg)
        assertEquals("4500", data.weeklyBudget)
        assertEquals(Gender.FEMALE, data.gender)
        assertEquals(GoalType.MAINTAIN, data.goalType)
        assertEquals(RegionId("moscow"), data.regionId)
    }

    @Test
    fun `empty profile values keep what the survey already had`() {
        val data = profile.copy(heightCm = 0, weightKg = 0.0, weeklyBudget = 0.0, goalType = GoalType.UNKNOWN)
            .toOnboardingData(OnboardingData(heightCm = "180"))

        assertEquals("180", data.heightCm)
        assertEquals("5000", data.weeklyBudget)
        assertEquals(GoalType.LOSE_WEIGHT, data.goalType)
    }

    @Test
    fun `the age saved in the profile fills the survey and goes back to the server`() {
        val data = profile.copy(ageYears = 41).toOnboardingData(OnboardingData())

        assertEquals("41", data.age)
        assertEquals(41, data.toProfile(profile.userId).ageYears)
    }
}
