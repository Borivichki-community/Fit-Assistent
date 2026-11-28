package dev.andre.nutritionist.android.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.ui.components.FullScreenLoading
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.UserRole
import dev.andre.nutritionist.domain.repository.ProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject

@Composable
internal fun PostAuthRoute(
    authRepository: AuthRepository,
    onDestination: (AppDestination) -> Unit,
    profileRepository: ProfileRepository = koinInject(),
) {
    var attempt by remember { mutableIntStateOf(0) }
    var result by remember(attempt) { mutableStateOf<Result<AppDestination>?>(null) }
    LaunchedEffect(attempt, authRepository, profileRepository) {
        val destination = runCatching {
            resolvePostAuthDestination(authRepository.getUserId(), authRepository.getUserRole(), profileRepository)
        }.onFailure { if (it is CancellationException) throw it }
        result = destination
        destination.onSuccess(onDestination)
    }
    PostAuthScreen(failed = result?.isFailure == true, onRetry = { attempt++ })
}

@Composable
private fun PostAuthScreen(failed: Boolean, onRetry: () -> Unit) {
    if (failed) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(stringResource(R.string.post_auth_profile_error))
            Button(onClick = onRetry) { Text(stringResource(R.string.post_auth_retry)) }
        }
    } else {
        FullScreenLoading()
    }
}

internal suspend fun resolvePostAuthDestination(
    userId: UserId?,
    role: UserRole?,
    profiles: ProfileRepository,
): AppDestination {
    if (userId == null) return AppDestination.Auth
    val cached = profiles.observeProfile(userId).first()
    if (cached != null) return cached.destination(role)
    val error = profiles.refreshProfile(userId).exceptionOrNull()
    if (error is DomainError.NotFound) return onboardingDestination(role)
    if (error != null) throw error
    return profiles.observeProfile(userId).first()?.destination(role) ?: onboardingDestination(role)
}

private fun Profile.destination(role: UserRole?): AppDestination =
    if (heightCm > 0 && weightKg > 0 && nutritionGoal.targetCalories > 0) {
        AppDestination.Dashboard
    } else {
        onboardingDestination(role)
    }

private fun onboardingDestination(role: UserRole?): AppDestination =
    if (role == null) AppDestination.RoleSelection else AppDestination.Registration
