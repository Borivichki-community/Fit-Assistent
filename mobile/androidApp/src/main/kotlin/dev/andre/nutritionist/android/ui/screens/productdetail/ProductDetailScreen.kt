package dev.andre.nutritionist.android.ui.screens.productdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.productdetail.ProductDetailEvent
import dev.andre.nutritionist.presentation.productdetail.ProductDetailUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDetailScreen(
    uiState: ProductDetailUiState,
    onEvent: (ProductDetailEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = FitIcons.ChevronLeft,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
                title = {
                    Text(
                        text = uiState.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(
                        onClick = { onEvent(ProductDetailEvent.Ui.ToggleFavorite) },
                        modifier = Modifier.testTag("product_favorite_button"),
                    ) {
                        Icon(
                            imageVector = if (uiState.isFavorite) FitIcons.Bookmark else FitIcons.Heart,
                            contentDescription = stringResource(
                                if (uiState.isFavorite) R.string.detail_favorite_added else R.string.detail_favorite_add,
                            ),
                            tint = if (uiState.isFavorite) {
                                extendedColors.emeraldAccent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                },
            )
        },
        modifier = modifier,
    ) { innerPadding ->
        when (val content = uiState.content) {
            ProductDetailUiState.Content.Loading -> {
                LoadingContent(modifier = Modifier.fillMaxSize().padding(innerPadding))
            }

            is ProductDetailUiState.Content.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(text = content.message, color = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.height(12.dp))
                    TextButton(onClick = { onEvent(ProductDetailEvent.Ui.Retry) }) {
                        Text(stringResource(R.string.retry_button))
                    }
                }
            }

            is ProductDetailUiState.Content.Ready -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (content.isSaving || content.isPublishing || content.isLoggingToDiary) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = extendedColors.emeraldAccent,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (uiState.category.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = uiState.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                        if (uiState.isPublic) {
                            Surface(
                                shape = CircleShape,
                                color = extendedColors.emeraldAccent.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = stringResource(R.string.detail_published_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = extendedColors.emeraldAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    PortionStepperCard(
                        portionWeightLabel = uiState.portionWeightLabel,
                        portionCaloriesLabel = uiState.portionCaloriesLabel,
                        portionProteinsLabel = uiState.portionProteinsLabel,
                        portionFatsLabel = uiState.portionFatsLabel,
                        portionCarbsLabel = uiState.portionCarbsLabel,
                        portionPriceLabel = uiState.portionPriceLabel,
                        dailyShareLabel = uiState.dailyShareLabel,
                        per100gSummaryLabel = uiState.per100gSummaryLabel,
                        onDelta = { delta -> onEvent(ProductDetailEvent.Ui.PortionDelta(delta)) },
                    )

                    if (uiState.isEditable) {
                        ProductEditableFieldsSection(uiState = uiState, onEvent = onEvent)

                        Button(
                            onClick = { onEvent(ProductDetailEvent.Ui.SaveClicked) },
                            enabled = !content.isSaving,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = extendedColors.emeraldAccent,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("product_save_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.detail_save_changes),
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        if (!uiState.isPublic) {
                            OutlinedButton(
                                onClick = { onEvent(ProductDetailEvent.Ui.PublishClicked) },
                                enabled = !content.isPublishing,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("product_publish_button"),
                            ) {
                                Text(stringResource(R.string.detail_publish))
                            }
                        }
                    } else {
                        ProductReadOnlyInfoSection(uiState = uiState)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (!uiState.isOwnedByCurrentUser) {
                                OutlinedButton(
                                    onClick = { onEvent(ProductDetailEvent.Ui.CloneToMineClicked) },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("product_clone_button"),
                                ) {
                                    Text(stringResource(R.string.detail_clone_to_mine))
                                }
                            }
                            Button(
                                onClick = { onEvent(ProductDetailEvent.Ui.AddToDiaryClicked) },
                                enabled = !content.isLoggingToDiary,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = extendedColors.emeraldAccent,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("product_add_to_diary_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.detail_add_to_diary),
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}
