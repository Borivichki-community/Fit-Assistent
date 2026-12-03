package dev.andre.nutritionist.android.ui.screens.statistics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.presentation.statistics.StatisticsEvent
import dev.andre.nutritionist.presentation.statistics.StatisticsNews
import dev.andre.nutritionist.presentation.statistics.StatisticsViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
fun StatisticsRoute(
    onNotificationsClick: () -> Unit,
    onDestinationSelected: (AppDestination) -> Unit,
    viewModel: StatisticsViewModel = koinViewModel(),
    authRepository: AuthRepository = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Каждое возвращение на экран перечитывает дневник и профиль.
    LifecycleResumeEffect(viewModel) {
        authRepository.getUserId()?.let { viewModel.dispatch(StatisticsEvent.Ui.Opened(it)) }
        onPauseOrDispose {}
    }

    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                StatisticsNews.OpenNotifications -> onNotificationsClick()
            }
        }
    }

    StatisticsScreen(
        state = state,
        onEvent = viewModel::dispatch,
        onDestinationSelected = onDestinationSelected,
    )
}
