package dev.andre.nutritionist.android.ui.screens.inbox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitScreenHeader
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.components.UnreadDot
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.inbox.InboxEvent
import dev.andre.nutritionist.presentation.inbox.InboxItemUi
import dev.andre.nutritionist.presentation.inbox.InboxUiState

@Composable
fun InboxScreen(
    state: InboxUiState,
    onEvent: (InboxEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            FitScreenHeader(title = stringResource(R.string.inbox_title), onBackClick = onBackClick)
            when (val content = state.content) {
                InboxUiState.Content.Loading -> Centered { CircularProgressIndicator() }
                is InboxUiState.Content.Error -> Centered {
                    Text(content.message, style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { onEvent(InboxEvent.Ui.Refresh) }) {
                        Text(stringResource(R.string.notifications_retry))
                    }
                }
                is InboxUiState.Content.Success -> InboxList(content, onEvent)
            }
        }
    }
}

@Composable
private fun InboxList(content: InboxUiState.Content.Success, onEvent: (InboxEvent.Ui) -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        content.offlineNotice?.let { notice ->
            Text(
                text = notice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.medium, vertical = Spacing.small)
                    .testTag("inbox_offline_notice"),
            )
        }
        if (content.days.isEmpty()) {
            Centered {
                Text(
                    text = stringResource(R.string.inbox_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(Spacing.medium),
                verticalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                item(key = "inbox_clear_all") {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        TextButton(onClick = { onEvent(InboxEvent.Ui.ClearAllClicked) }) {
                            Text(stringResource(R.string.inbox_clear_all))
                        }
                    }
                }
                content.days.forEach { day ->
                    item(key = "day:${day.label}") {
                        Text(
                            text = day.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(day.items, key = { it.key }) { item -> InboxCard(item, onEvent) }
                }
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
            modifier = Modifier.padding(Spacing.large),
        ) { content() }
    }
}

@Composable
private fun InboxCard(item: InboxItemUi, onEvent: (InboxEvent.Ui) -> Unit) {
    val colors = FitThemeTokens.colors
    Surface(
        onClick = { onEvent(InboxEvent.Ui.ItemClicked(item.key)) },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (item.isUnread) colors.emeraldAccent else colors.glassBorderLevel1),
        modifier = Modifier.fillMaxWidth().testTag("inbox_item_${item.key}"),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (item.isUnread) UnreadDot()
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (item.isUnread) colors.emeraldAccent else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = item.timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = { onEvent(InboxEvent.Ui.DeleteClicked(item.key)) },
                    modifier = Modifier.testTag("inbox_delete_${item.key}"),
                ) { Text(stringResource(R.string.inbox_delete)) }
            }
            Text(
                text = item.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            item.answerLinkId?.let { linkId ->
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                    Button(
                        onClick = { onEvent(InboxEvent.Ui.AnswerClicked(linkId, accept = true)) },
                        enabled = !item.isBusy,
                    ) { Text(stringResource(R.string.notifications_accept)) }
                    OutlinedButton(
                        onClick = { onEvent(InboxEvent.Ui.AnswerClicked(linkId, accept = false)) },
                        enabled = !item.isBusy,
                    ) { Text(stringResource(R.string.notifications_decline)) }
                }
            }
        }
    }
}
