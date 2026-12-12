package dev.andre.nutritionist.android.ui.screens.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.progress.ProgressEvent
import dev.andre.nutritionist.presentation.progress.ProgressNews
import dev.andre.nutritionist.presentation.progress.ProgressUiState
import dev.andre.nutritionist.presentation.progress.ProgressViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
fun ProgressRoute(
    userId: UserId,
    onBackClick: () -> Unit,
    onSwitchRole: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProgressViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(userId) {
        viewModel.dispatch(ProgressEvent.Ui.Load(userId, isOwn = true))
    }

    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is ProgressNews.ShowSnackbar -> snackbarHostState.showSnackbar(news.message)
            }
        }
    }

    ProgressScreen(
        state = state,
        onEvent = viewModel::dispatch,
        onBackClick = onBackClick,
        onSwitchRole = onSwitchRole,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
        photos = { ProgressPhotosRoute(userId, isOwn = true) },
    )
}

/** Замеры клиента в его дневнике у тренера: только просмотр. */
@Composable
fun ClientProgressRoute(
    clientId: UserId,
    /** Растёт с каждым жестом «потянуть вниз» в дневнике клиента. */
    refreshTick: Int = 0,
    viewModel: ProgressViewModel = koinViewModel(key = "progress_${clientId.raw}"),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(clientId) {
        viewModel.dispatch(ProgressEvent.Ui.Load(clientId, isOwn = false))
    }
    LaunchedEffect(refreshTick) { if (refreshTick > 0) viewModel.dispatch(ProgressEvent.Ui.Refresh) }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.medium)) {
        ClientProgressSection(state, viewModel::dispatch)
        ProgressPhotosRoute(clientId, isOwn = false, refreshTick = refreshTick)
    }
}

/** Показывается внутри списка дневника, поэтому без собственной прокрутки. */
@Composable
fun ClientProgressSection(state: ProgressUiState, onEvent: (ProgressEvent.Ui) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Text(
            stringResource(R.string.progress_client_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
        // Обновление — жестом «потянуть вниз» по дневнику, без отдельной кнопки.
        state.notice?.let { notice -> ProgressNotice(notice, state.isRefreshing, onRefresh = null) }
        when (val content = state.content) {
            ProgressUiState.Content.Loading -> Unit
            is ProgressUiState.Content.Empty -> Text(content.message, color = MaterialTheme.colorScheme.onSurfaceVariant)
            is ProgressUiState.Content.Success -> {
                ProgressDynamics(content) { onEvent(ProgressEvent.Ui.MetricSelected(it)) }
                content.days.take(RECENT_DAYS).forEach { ProgressDayCard(it, onClick = null) }
            }
        }
    }
}

private const val RECENT_DAYS = 7
