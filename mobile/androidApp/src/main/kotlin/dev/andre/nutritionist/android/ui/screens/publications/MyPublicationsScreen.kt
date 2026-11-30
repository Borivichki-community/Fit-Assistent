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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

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
                    state.allowance?.let { allowance ->
                        item {
                            AllowanceCard(
                                allowance = allowance,
                                onRequest = { onEvent(MyPublicationsEvent.Ui.TrustRequestClicked) },
                            )
                        }
                    }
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
    state.trustMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { onEvent(MyPublicationsEvent.Ui.TrustRequestDismissed) },
            title = { Text(stringResource(R.string.publications_trust_title)) },
            text = {
                OutlinedTextField(
                    value = message,
                    onValueChange = { onEvent(MyPublicationsEvent.Ui.TrustMessageChanged(it)) },
                    label = { Text(stringResource(R.string.publications_trust_message)) },
                    modifier = Modifier.fillMaxWidth().testTag("trust_message"),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { onEvent(MyPublicationsEvent.Ui.TrustRequestConfirmed) },
                    modifier = Modifier.testTag("trust_send"),
                ) {
                    Text(stringResource(R.string.publications_trust_send))
                }
            },
            dismissButton = {
                TextButton(onClick = { onEvent(MyPublicationsEvent.Ui.TrustRequestDismissed) }) {
                    Text(stringResource(R.string.plans_cancel))
                }
            },
        )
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
private fun AllowanceCard(
    allowance: MyPublicationsUiState.Allowance,
    onRequest: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().testTag("publications_allowance"),
    ) {
        Column(modifier = Modifier.padding(Spacing.medium)) {
            Text(allowance.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Text(
                text = allowance.note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (allowance.canRequest) {
                TextButton(onClick = onRequest, modifier = Modifier.testTag("trust_request")) {
                    Text(stringResource(R.string.publications_trust_title))
                }
            }
        }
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
