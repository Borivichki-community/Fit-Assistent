package dev.andre.nutritionist.android.ui.screens.inbox

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.inbox.InboxEvent
import dev.andre.nutritionist.presentation.inbox.InboxNews
import dev.andre.nutritionist.presentation.inbox.InboxTarget
import dev.andre.nutritionist.presentation.inbox.InboxViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun InboxRoute(
    userId: UserId,
    onBackClick: () -> Unit,
    onOpen: (InboxTarget) -> Unit,
    viewModel: InboxViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(userId) { viewModel.dispatch(InboxEvent.Ui.Load(userId)) }

    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is InboxNews.ShowMessage -> launch { snackbarHostState.showSnackbar(news.message) }
                is InboxNews.Open -> onOpen(news.target)
            }
        }
    }

    InboxScreen(
        state = state,
        onEvent = viewModel::dispatch,
        onBackClick = onBackClick,
        snackbarHostState = snackbarHostState,
    )
}
