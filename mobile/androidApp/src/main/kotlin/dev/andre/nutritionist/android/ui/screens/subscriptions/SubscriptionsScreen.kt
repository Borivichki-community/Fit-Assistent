package dev.andre.nutritionist.android.ui.screens.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.FitScreenHeader
import dev.andre.nutritionist.android.ui.components.RemotePhoto
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.subscriptions.SubscriptionUi
import dev.andre.nutritionist.presentation.subscriptions.SubscriptionsEvent
import dev.andre.nutritionist.presentation.subscriptions.SubscriptionsNews
import dev.andre.nutritionist.presentation.subscriptions.SubscriptionsUiState
import dev.andre.nutritionist.presentation.subscriptions.SubscriptionsViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun SubscriptionsRoute(
    onBackClick: () -> Unit,
    onOpenAuthor: (UserId) -> Unit,
    viewModel: SubscriptionsViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.dispatch(SubscriptionsEvent.Ui.Opened) }
    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is SubscriptionsNews.ShowMessage -> launch { snackbar.showSnackbar(news.message) }
            }
        }
    }
    SubscriptionsScreen(state, viewModel::dispatch, onBackClick, onOpenAuthor, snackbar)
}

/** Авторы, на которых подписан пользователь; нажатие открывает их рецепты, продукты и планы. */
@Composable
fun SubscriptionsScreen(
    state: SubscriptionsUiState,
    onEvent: (SubscriptionsEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    onOpenAuthor: (UserId) -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            FitScreenHeader(title = stringResource(R.string.subscriptions_title), onBackClick = onBackClick)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(Spacing.medium),
                verticalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                items(state.authors, key = { it.id.raw }) { author ->
                    SubscriptionRow(
                        author = author,
                        onOpen = { onOpenAuthor(author.id) },
                        onUnfollow = { onEvent(SubscriptionsEvent.Ui.UnfollowClicked(author.id)) },
                    )
                }
                state.message?.let { message ->
                    item { Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (state.canRetry) {
                    item {
                        TextButton(onClick = { onEvent(SubscriptionsEvent.Ui.Retry) }) {
                            Text(stringResource(R.string.retry_button))
                        }
                    }
                }
                if (state.canLoadMore) {
                    item {
                        TextButton(
                            onClick = { onEvent(SubscriptionsEvent.Ui.LoadMore) },
                            modifier = Modifier.testTag("subscriptions_more"),
                        ) { Text(stringResource(R.string.subscriptions_more)) }
                    }
                }
                if (state.isLoading) {
                    item { CircularProgressIndicator(modifier = Modifier.size(28.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SubscriptionRow(author: SubscriptionUi, onOpen: () -> Unit, onUnfollow: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen).testTag("subscription_${author.id.raw}"),
    ) {
        Row(
            modifier = Modifier.padding(Spacing.medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.medium),
        ) {
            RemotePhoto(
                ref = author.avatar,
                contentDescription = null,
                modifier = Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Icon(FitIcons.Profile, contentDescription = null, modifier = Modifier.size(24.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(author.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(author.followersLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onUnfollow, enabled = !author.isBusy) { Text(stringResource(R.string.subscriptions_unfollow)) }
        }
    }
}
