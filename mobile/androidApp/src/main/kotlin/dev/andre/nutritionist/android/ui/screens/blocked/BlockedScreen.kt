package dev.andre.nutritionist.android.ui.screens.blocked

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitScreenHeader
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.presentation.blocked.BlockedEvent
import dev.andre.nutritionist.presentation.blocked.BlockedNews
import dev.andre.nutritionist.presentation.blocked.BlockedUiState
import dev.andre.nutritionist.presentation.blocked.BlockedViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun BlockedRoute(
    onBackClick: () -> Unit,
    viewModel: BlockedViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.dispatch(BlockedEvent.Ui.Opened) }
    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is BlockedNews.ShowMessage -> launch { snackbar.showSnackbar(news.message) }
            }
        }
    }
    BlockedScreen(state, viewModel::dispatch, onBackClick, snackbar)
}

@Composable
fun BlockedScreen(
    state: BlockedUiState,
    onEvent: (BlockedEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            FitScreenHeader(title = stringResource(R.string.blocked_title), onBackClick = onBackClick)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(Spacing.medium),
                verticalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                items(state.users, key = { it.id.raw }) { user ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(modifier = Modifier.padding(Spacing.medium), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                user.name,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { onEvent(BlockedEvent.Ui.UnblockClicked(user.id)) },
                                enabled = !user.isBusy,
                                modifier = Modifier.testTag("unblock_${user.id.raw}"),
                            ) { Text(stringResource(R.string.blocked_unblock)) }
                        }
                    }
                }
                state.message?.let { message ->
                    item { Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (state.canRetry) {
                    item {
                        TextButton(onClick = { onEvent(BlockedEvent.Ui.Opened) }) {
                            Text(stringResource(R.string.retry_button))
                        }
                    }
                }
                if (state.isLoading) {
                    item { CircularProgressIndicator(modifier = Modifier.size(28.dp)) }
                }
            }
        }
    }
}
