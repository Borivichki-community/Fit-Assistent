package dev.andre.nutritionist.android.ui.screens

import dev.andre.nutritionist.presentation.inbox.InboxBadgeViewModel
import dev.andre.nutritionist.android.ui.components.HeroPhoto
import dev.andre.nutritionist.android.ui.components.rememberPhotoPicker
import dev.andre.nutritionist.android.ui.openLink
import dev.andre.nutritionist.android.ui.SUPPORT_COMMUNITY_URL
import dev.andre.nutritionist.android.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import android.net.Uri
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import dev.andre.nutritionist.presentation.photo.PhotoEvent
import dev.andre.nutritionist.presentation.photo.PhotoNews
import dev.andre.nutritionist.presentation.photo.PhotoViewModel
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.auth.AuthNews
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.auth.AuthViewModel
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.profile.ProfileEvent
import dev.andre.nutritionist.presentation.profile.ProfileNews
import dev.andre.nutritionist.presentation.profile.ProfileViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

/**
 * Stateful Route экрана профиля.
 * Подключается к ViewModel, слушает News и управляет переходами.
 */
@Composable
fun ProfileRoute(
    userId: UserId,
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit = {},
    onNavigateToEdit: (UserId) -> Unit = {},
    onCreateProfileClick: () -> Unit = {},
    onEditAccountClick: () -> Unit = {},
    onOpenSubscriptionsClick: () -> Unit = {},
    onLogoutClick: () -> Unit = {},
    onLogoutSuccess: () -> Unit = {},
    isLoggingOut: Boolean = false,
    onDestinationSelected: (AppDestination) -> Unit = {},
    /** Анкета тренера — отдельная страница; кнопка рядом с «Поделиться профилем», только у тренера. */
    onCoachSurveyClick: (() -> Unit)? = null,
    onSettingsClick: () -> Unit = {},
    onNotificationsClick: () -> Unit = {},
    onInboxClick: () -> Unit = {},
    onOpenPublicationsClick: () -> Unit = {},
    viewModel: ProfileViewModel = koinViewModel(),
    authViewModel: AuthViewModel = koinViewModel(),
    authRepository: AuthRepository = koinInject(),
    badgeViewModel: InboxBadgeViewModel = koinViewModel(),
    photoViewModel: PhotoViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val displayName = remember(authRepository) { authRepository.getUserDisplayName() }
    val email = remember(authRepository) { authRepository.getUserEmail() }
    val userRole = authRepository.getUserRole()
    val hasUnread by badgeViewModel.hasUnread.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val noBrowserMessage = stringResource(R.string.link_open_failed)

    LaunchedEffect(userId) { badgeViewModel.watch(userId) }

    LaunchedEffect(userId, displayName, email, userRole) {
        viewModel.dispatch(
            ProfileEvent.Ui.LoadProfile(
                userId = userId,
                displayName = displayName,
                email = email,
                userRole = userRole,
            ),
        )
    }

    LaunchedEffect(Unit) {
        viewModel.news.collect { news ->
            when (news) {
                is ProfileNews.NavigateToEdit -> onNavigateToEdit(news.userId)
                is ProfileNews.ShowSnackbar -> snackbarHostState.showSnackbar(news.message)
                ProfileNews.ProfileSaved -> Unit
            }
        }
    }

    LaunchedEffect(authViewModel) {
        authViewModel.news.collect { news ->
            when (news) {
                is AuthNews.NavigateAfterProfileCheck -> Unit
                is AuthNews.NavigateToAuth -> onLogoutSuccess()
                is AuthNews.LaunchAuthTab -> Unit
                is AuthNews.NavigateToMain -> Unit
                is AuthNews.ShowSnackbar -> snackbarHostState.showSnackbar(news.message)
            }
        }
    }

    val avatarState by photoViewModel.state.collectAsStateWithLifecycle()
    val pickAvatar = rememberPhotoPicker(
        onRemove = { photoViewModel.dispatch(PhotoEvent.Ui.RemoveClicked) }.takeIf { avatarState.photo != null },
    ) { photoViewModel.dispatch(PhotoEvent.Ui.Picked(it)) }

    LaunchedEffect(userId) {
        photoViewModel.dispatch(PhotoEvent.Ui.ProfileOpened(userId))
    }

    LaunchedEffect(photoViewModel) {
        photoViewModel.news.collect { news ->
            when (news) {
                is PhotoNews.ShowMessage -> scope.launch { snackbarHostState.showSnackbar(news.message) }
                is PhotoNews.Changed -> Unit
            }
        }
    }

    ProfileScreen(
        avatar = HeroPhoto(
            ref = avatarState.photo,
            isBusy = avatarState.isBusy,
            onPick = pickAvatar.takeIf { avatarState.canEdit },
        ),
        state = state,
        onEvent = viewModel::dispatch,
        modifier = modifier,
        onLogoutClick = onLogoutClick,
        onSettingsClick = onSettingsClick,
        onNotificationsClick = onNotificationsClick,
        onOpenPublicationsClick = onOpenPublicationsClick,
        hasNotifications = hasUnread,
        onInboxClick = onInboxClick,
        onHelpClick = {
            if (!context.openLink(Uri.parse(SUPPORT_COMMUNITY_URL))) {
                scope.launch { snackbarHostState.showSnackbar(noBrowserMessage) }
            }
        },
        isLoggingOut = isLoggingOut,
        onCreateProfileClick = onCreateProfileClick,
        onEditAccountClick = onEditAccountClick,
        onOpenSubscriptionsClick = onOpenSubscriptionsClick,
        onDestinationSelected = onDestinationSelected,
        snackbarHostState = snackbarHostState,
        onCoachSurveyClick = onCoachSurveyClick,
    )
}
