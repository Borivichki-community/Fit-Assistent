package dev.andre.nutritionist.android.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.auth.AuthEvent
import dev.andre.nutritionist.android.auth.AuthNews
import dev.andre.nutritionist.android.auth.AuthUiState
import dev.andre.nutritionist.android.auth.AuthViewModel
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.UserRole
import dev.andre.nutritionist.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.first

@Composable
internal fun PostAuthRoute(
    viewModel: AuthViewModel,
    onDestination: (AppDestination) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.dispatch(AuthEvent.Ui.CheckProfile)
        viewModel.news.collect { news ->
            when (news) {
                is AuthNews.NavigateAfterProfileCheck -> onDestination(news.destination)
                AuthNews.NavigateToAuth -> onDestination(AppDestination.Auth)
                is AuthNews.LaunchAuthTab,
                AuthNews.NavigateToMain,
                is AuthNews.ShowSnackbar,
                -> Unit
            }
        }
    }
    PostAuthScreen(
        failed = state.content is AuthUiState.Content.Error,
        onRetry = { viewModel.dispatch(AuthEvent.Ui.CheckProfile) },
        onSwitchAccount = { viewModel.dispatch(AuthEvent.Ui.LogoutClicked) },
    )
}

@Composable
private fun PostAuthScreen(failed: Boolean, onRetry: () -> Unit, onSwitchAccount: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            if (failed) {
                Text(stringResource(R.string.post_auth_profile_error))
                Button(onClick = onRetry) { Text(stringResource(R.string.post_auth_retry)) }
                TextButton(onClick = onSwitchAccount) { Text(stringResource(R.string.post_auth_switch_account)) }
            } else {
                CircularProgressIndicator()
                Text(stringResource(R.string.post_auth_loading_profile))
            }
        }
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
