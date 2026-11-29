package dev.andre.nutritionist.android.ui.screens.publications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.ErrorContent
import dev.andre.nutritionist.android.ui.components.FitScreenHeader
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.presentation.publications.MyPublicationsEvent
import dev.andre.nutritionist.presentation.publications.MyPublicationsUiState
import dev.andre.nutritionist.presentation.publications.PublicationRef

@Composable
fun MyPublicationsScreen(
    state: MyPublicationsUiState,
    onEvent: (MyPublicationsEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    onOpen: (PublicationRef) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            FitScreenHeader(title = stringResource(R.string.publications_title), onBackClick = onBackClick)
            when (val content = state.content) {
                MyPublicationsUiState.Content.Loading -> LoadingContent(modifier = Modifier.weight(1f))
                is MyPublicationsUiState.Content.Error -> ErrorContent(
                    message = content.message,
                    onRetry = { onEvent(MyPublicationsEvent.Ui.Retry) },
                    modifier = Modifier.weight(1f),
                )
                is MyPublicationsUiState.Content.Success -> LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(Spacing.small),
                ) {
                    if (content.recipes.isEmpty() && content.products.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.publications_empty),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (content.recipes.isNotEmpty()) {
                        item { PublicationsTitle(stringResource(R.string.publications_recipes)) }
                    }
                    items(content.recipes, key = { it.ref.key }) { item ->
                        PublicationCard(
                            item = item,
                            actionLabel = stringResource(R.string.plans_unpublish),
                            onClick = { onOpen(item.ref) },
                            onActionClick = { onEvent(MyPublicationsEvent.Ui.UnpublishClicked(item.ref)) },
                        )
                    }
                    if (content.products.isNotEmpty()) {
                        item { PublicationsTitle(stringResource(R.string.publications_products)) }
                    }
                    items(content.products, key = { it.ref.key }) { item ->
                        PublicationCard(
                            item = item,
                            actionLabel = stringResource(R.string.plans_unpublish),
                            onClick = { onOpen(item.ref) },
                            onActionClick = { onEvent(MyPublicationsEvent.Ui.UnpublishClicked(item.ref)) },
                        )
                    }
                }
            }
        }
    }
    state.confirmTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { onEvent(MyPublicationsEvent.Ui.ConfirmDismissed) },
            title = { Text(stringResource(R.string.publications_confirm_title)) },
            text = { Text(stringResource(R.string.publications_confirm_text, title)) },
            confirmButton = {
                TextButton(onClick = { onEvent(MyPublicationsEvent.Ui.UnpublishConfirmed) }) {
                    Text(stringResource(R.string.plans_unpublish))
                }
            },
            dismissButton = {
                TextButton(onClick = { onEvent(MyPublicationsEvent.Ui.ConfirmDismissed) }) {
                    Text(stringResource(R.string.plans_cancel))
                }
            },
        )
    }
}

@Composable
internal fun PublicationsTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onBackground,
    )
}
