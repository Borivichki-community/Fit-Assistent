package dev.andre.nutritionist.android.ui.screens.notifications

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.notifications.SystemNotifier
import dev.andre.nutritionist.presentation.notifications.NotificationsEvent
import dev.andre.nutritionist.presentation.notifications.NotificationsNews
import dev.andre.nutritionist.presentation.notifications.NotificationsViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
fun NotificationsRoute(
    onBackClick: () -> Unit,
    viewModel: NotificationsViewModel = koinViewModel(),
    authRepository: AuthRepository = koinInject(),
    notifier: SystemNotifier = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.dispatch(NotificationsEvent.Ui.PermissionResult(granted))
    }

    LaunchedEffect(Unit) {
        authRepository.getUserId()?.let { viewModel.dispatch(NotificationsEvent.Ui.Load(it)) }
    }

    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is NotificationsNews.ShowMessage -> launch { snackbarHostState.showSnackbar(news.message) }
                NotificationsNews.RequestPermission -> if (!notifier.canPost()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.dispatch(NotificationsEvent.Ui.PermissionResult(granted = false))
                    }
                }
            }
        }
    }

    NotificationsScreen(
        state = state,
        onEvent = viewModel::dispatch,
        onBackClick = onBackClick,
        snackbarHostState = snackbarHostState,
    )
}
