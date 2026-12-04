package dev.andre.nutritionist.android.ui.screens.publications

import androidx.compose.material3.TextButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.testTag
import dev.andre.nutritionist.android.ui.dialogs.ShareLinkDialog
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.ErrorContent
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.FitScreenHeader
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.components.RemotePhoto
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.publications.AuthorPageEvent
import dev.andre.nutritionist.presentation.publications.AuthorPageUiState
import dev.andre.nutritionist.presentation.publications.PublicationItemUiModel
import dev.andre.nutritionist.presentation.publications.PublicationRef

@Composable
fun AuthorScreen(
    state: AuthorPageUiState,
    onEvent: (AuthorPageEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    onOpen: (PublicationRef) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    /** Предложение тренера под карточкой автора; у него своё состояние. */
    coachOffer: @Composable () -> Unit = {},
    onReportClick: (String) -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            FitScreenHeader(title = stringResource(R.string.author_title), onBackClick = onBackClick)
            when (val content = state.content) {
                AuthorPageUiState.Content.Loading -> LoadingContent(modifier = Modifier.weight(1f))
                is AuthorPageUiState.Content.Error -> ErrorContent(
                    message = content.message,
                    onRetry = { onEvent(AuthorPageEvent.Ui.Retry) },
                    modifier = Modifier.weight(1f),
                )
                is AuthorPageUiState.Content.Success -> {
                    val copyLabel = stringResource(R.string.plans_fork).takeIf { content.canCopy }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(Spacing.medium),
                        verticalArrangement = Arrangement.spacedBy(Spacing.small),
                    ) {
                        item { AuthorCard(content, onEvent) }
                        item { coachOffer() }
                        content.blockLabel?.let { blockLabel ->
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                                    TextButton(
                                        onClick = { onReportClick(content.name) },
                                        modifier = Modifier.testTag("author_report"),
                                    ) { Text(stringResource(R.string.author_report)) }
                                    TextButton(
                                        onClick = { onEvent(AuthorPageEvent.Ui.BlockClicked) },
                                        enabled = content.isBlockEnabled,
                                        modifier = Modifier.testTag("author_block"),
                                    ) { Text(blockLabel, color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                        publications(
                            title = R.string.publications_recipes,
                            items = content.recipes,
                            copyLabel = copyLabel,
                            onOpen = onOpen,
                            onEvent = onEvent,
                        )
                        publications(
                            title = R.string.publications_products,
                            items = content.products,
                            copyLabel = copyLabel,
                            onOpen = onOpen,
                            onEvent = onEvent,
                        )
                        if (content.recipes.isEmpty() && content.products.isEmpty()) {
                            item {
                                Text(
                                    text = stringResource(R.string.author_empty),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.publications(
    title: Int,
    items: List<PublicationItemUiModel>,
    copyLabel: String?,
    onOpen: (PublicationRef) -> Unit,
    onEvent: (AuthorPageEvent.Ui) -> Unit,
) {
    if (items.isEmpty()) return
    item { PublicationsTitle(stringResource(title)) }
    items(items, key = { it.ref.key }) { item ->
        PublicationCard(
            item = item,
            actionLabel = copyLabel,
            onClick = { onOpen(item.ref) },
            onActionClick = { onEvent(AuthorPageEvent.Ui.CopyClicked(item.ref)) },
        )
    }
}

@Composable
private fun AuthorCard(content: AuthorPageUiState.Content.Success, onEvent: (AuthorPageEvent.Ui) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Spacing.cardRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel1),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.medium),
            ) {
                RemotePhoto(
                    ref = content.avatar,
                    contentDescription = stringResource(R.string.content_avatar),
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Icon(
                        imageVector = FitIcons.Profile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = content.name,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = content.followersLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = FitThemeTokens.colors.emeraldAccent,
                    )
                }
            }
            content.statusLabel?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            content.share?.let { share ->
                var isSharing by remember(share) { mutableStateOf(false) }
                OutlinedButton(
                    onClick = { isSharing = true },
                    modifier = Modifier.fillMaxWidth().testTag("author_share"),
                ) { Text(stringResource(R.string.profile_share)) }
                if (isSharing) ShareLinkDialog(share = share, onDismiss = { isSharing = false })
            }
            content.followLabel?.let { label ->
                Button(
                    onClick = { onEvent(AuthorPageEvent.Ui.FollowClicked) },
                    enabled = content.isFollowEnabled,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(label) }
            }
        }
    }
}
