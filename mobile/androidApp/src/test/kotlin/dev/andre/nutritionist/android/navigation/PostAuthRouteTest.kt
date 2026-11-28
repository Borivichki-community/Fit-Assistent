package dev.andre.nutritionist.android.navigation

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ActivityLevel
import dev.andre.nutritionist.domain.model.Gender
import dev.andre.nutritionist.domain.model.GoalType
import dev.andre.nutritionist.domain.model.NutritionGoal
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.ProfileId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.UserRole
import dev.andre.nutritionist.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Instant

class PostAuthRouteTest {
    private val userId = UserId("onboarding-test")
    private val complete = Profile(
        id = ProfileId("profile"),
        userId = userId,
        heightCm = 175,
        weightKg = 70.0,
        gender = Gender.entries.first(),
        activityLevel = ActivityLevel.entries.first(),
        goalType = GoalType.entries.first(),
        nutritionGoal = NutritionGoal(2000, 100.0, 60.0, 250.0),
        weeklyBudget = 5000.0,
        updatedAt = Instant.fromEpochMilliseconds(0),
    )

    @Test
    fun `missing profile prompts for role then onboarding`() = runTest {
        val profiles = Profiles(refreshError = DomainError.NotFound("profile", userId.raw))
        assertEquals(AppDestination.RoleSelection, resolvePostAuthDestination(userId, null, profiles))
        assertEquals(AppDestination.Registration, resolvePostAuthDestination(userId, UserRole.CLIENT, profiles))
    }

    @Test
    fun `incomplete profile opens onboarding and complete profile opens diary`() = runTest {
        assertEquals(
            AppDestination.Registration,
            resolvePostAuthDestination(userId, UserRole.CLIENT, Profiles(complete.copy(heightCm = 0))),
        )
        assertEquals(AppDestination.Dashboard, resolvePostAuthDestination(userId, null, Profiles(complete)))
    }

    private class Profiles(
        private val profile: Profile? = null,
        private val refreshError: Throwable? = null,
    ) : ProfileRepository {
        override fun observeProfile(userId: UserId) = flowOf(profile)
        override suspend fun getProfile(userId: UserId) = profile
        override suspend fun refreshProfile(userId: UserId) = refreshError?.let { Result.failure(it) } ?: Result.success(Unit)
        override suspend fun updateProfile(profile: Profile) = Result.success(profile)
    }
}
