package dev.andre.nutritionist.android.ui.screens.productdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.DetailBottomActionsStack
import dev.andre.nutritionist.android.ui.components.DetailHeroCard
import dev.andre.nutritionist.android.ui.components.DetailNutritionMatrixSection
import dev.andre.nutritionist.android.ui.components.DetailTitleAndTagsHeader
import dev.andre.nutritionist.android.ui.components.DetailTopBar
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.dialogs.AddToDiaryPickerSheet
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.productdetail.ProductDetailEvent
import dev.andre.nutritionist.presentation.productdetail.ProductDetailUiState
import kotlinx.coroutines.launch

@Composable
fun ProductDetailScreen(
    uiState: ProductDetailUiState,
    onEvent: (ProductDetailEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors
    val coroutineScope = rememberCoroutineScope()

    var isEditingTitle by remember(uiState.isCreateMode) {
        mutableStateOf(uiState.isCreateMode)
    }
    var isEditingPrice by remember(uiState.isCreateMode) {
        mutableStateOf(uiState.isCreateMode)
    }
    var isEditingNutrition by remember(uiState.isCreateMode) {
        mutableStateOf(uiState.isCreateMode)
    }
    var isEditingDescription by remember(uiState.isCreateMode) {
        mutableStateOf(uiState.isCreateMode)
    }
    var showAddToDiarySheet by remember { mutableStateOf(false) }

    val sharePlaceholderMsg = stringResource(R.string.detail_share)
    val reportPlaceholderMsg = stringResource(R.string.detail_report_issue)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            DetailTopBar(
                title = stringResource(R.string.product_detail_screen_title),
                showMiniAvatarBadge = false,
                onBackClick = onBackClick,
                onShareClick = {
                    coroutineScope.launch { snackbarHostState.showSnackbar(sharePlaceholderMsg) }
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
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    if (content.isSaving || content.isPublishing || content.isLoggingToDiary) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = extendedColors.emeraldAccent,
                        )
                    }

                    // 1. Hero Photo Card (цена порции + единица цены + бейдж верификации)
                    DetailHeroCard(
                        primaryBadgeText = uiState.portionPriceLabel ?: uiState.per100gSummaryLabel,
                        primaryBadgeHighlight = uiState.portionPriceLabel != null,
                        secondaryBadgeText = uiState.priceBasisLabel,
                        statusBadgeText = when {
                            uiState.isVerified -> stringResource(R.string.detail_verified_badge)
                            uiState.isPublic -> stringResource(R.string.detail_published_badge).uppercase()
                            else -> stringResource(R.string.detail_private_badge)
                        },
                        isRecipe = false,
                        showCameraButton = false,
                    )

                    // 2. Заголовок + Категория + единственное Избранное + точечное редактирование названия
                    DetailTitleAndTagsHeader(
                        overline = uiState.categoryOverline,
                        title = uiState.title,
                        isFavorite = uiState.isFavorite,
                        tags = uiState.tags,
                        onToggleFavorite = { onEvent(ProductDetailEvent.Ui.ToggleFavorite) },
                        favoriteButtonTag = "product_favorite_button",
                        isEditable = uiState.isEditable,
                        isEditingTitle = uiState.isEditable && isEditingTitle,
                        editTitleTag = "product_title_edit_toggle",
                        onEditTitleClick = if (uiState.isCreateMode) null else ({
                            if (uiState.isEditable) {
                                isEditingTitle = !isEditingTitle
                            } else {
                                onEvent(ProductDetailEvent.Ui.CloneToMineClicked)
                            }
                        }),
                        editableTitleContent = {
                            ProductTitleEditorCard(uiState = uiState, onEvent = onEvent)
                        },
                    )

                    // 3. Компактный степпер порции + отдельная правка цены / единицы
                    PortionStepperCard(
                        portionWeightLabel = uiState.portionWeightLabel,
                        portionPriceLabel = uiState.portionPriceLabel,
                        per100gSummaryLabel = uiState.per100gSummaryLabel,
                        isEditable = uiState.isEditable,
                        isEditingPrice = uiState.isEditable && isEditingPrice,
                        showEditAction = !uiState.isCreateMode,
                        onTogglePriceEdit = {
                            if (uiState.isEditable) {
                                isEditingPrice = !isEditingPrice
                            } else {
                                onEvent(ProductDetailEvent.Ui.CloneToMineClicked)
                            }
                        },
                        onDelta = { delta -> onEvent(ProductDetailEvent.Ui.PortionDelta(delta)) },
                        priceEditorContent = {
                            ProductPriceEditorCard(uiState = uiState, onEvent = onEvent)
                        },
                    )

                    // 4. Пищевая ценность (КБЖУ) 2x2 матрица + правка ТОЛЬКО КБЖУ при нажатии «Изменить»
                    DetailNutritionMatrixSection(
                        matrix = uiState.nutritionMatrix,
                        actionButtonLabel = if (uiState.isEditable && !uiState.isCreateMode) {
                            stringResource(
                                if (isEditingNutrition) R.string.detail_done_mini else R.string.detail_edit_short,
                            )
                        } else {
                            stringResource(R.string.detail_edit_short)
                        },
                        onActionClick = {
                            if (uiState.isEditable) {
                                isEditingNutrition = !isEditingNutrition
                            } else {
                                onEvent(ProductDetailEvent.Ui.CloneToMineClicked)
                            }
                        },
                    )

                    if (uiState.isEditable && isEditingNutrition) {
                        ProductNutritionEditorCard(uiState = uiState, onEvent = onEvent)
                    }

                    // 5. Описание продукта + правка ТОЛЬКО описания, производителя и штрихкода
                    ProductDescriptionSection(
                        uiState = uiState,
                        isEditingMetadata = uiState.isEditable && isEditingDescription,
                        showEditAction = !uiState.isCreateMode,
                        onToggleEdit = {
                            if (uiState.isEditable) {
                                isEditingDescription = !isEditingDescription
                            } else {
                                onEvent(ProductDetailEvent.Ui.CloneToMineClicked)
                            }
                        },
                        onEvent = onEvent,
                        onVerifyBarcode = {
                            val code = uiState.barcode.ifBlank { "—" }
                            coroutineScope.launch { snackbarHostState.showSnackbar("Штрихкод: $code") }
                        },
                    )

                    // 6. Нижний стек CTA кнопок
                    val isBusy = content.isSaving || content.isPublishing || content.isLoggingToDiary
                    if (uiState.isEditable) {
                        DetailBottomActionsStack(
                            primaryLabel = stringResource(R.string.detail_save_changes),
                            primaryTag = "product_save_button",
                            primaryEnabled = !isBusy,
                            onPrimaryClick = { onEvent(ProductDetailEvent.Ui.SaveClicked) },
                            secondaryLeftLabel = stringResource(R.string.detail_add_to_diary),
                            secondaryLeftIcon = FitIcons.Document,
                            secondaryLeftTag = "product_add_to_diary_button",
                            secondaryLeftEnabled = !isBusy,
                            onSecondaryLeftClick = { showAddToDiarySheet = true },
                            secondaryMidLabel = stringResource(
                                if (uiState.isPublic) R.string.detail_published_badge else R.string.detail_publish,
                            ),
                            secondaryMidIcon = FitIcons.Rocket,
                            secondaryMidTag = if (uiState.isPublic) null else "product_publish_button",
                            secondaryMidEnabled = !isBusy && !uiState.isPublic,
                            onSecondaryMidClick = { onEvent(ProductDetailEvent.Ui.PublishClicked) },
                            secondaryRightLabel = stringResource(R.string.detail_share),
                            secondaryRightIcon = FitIcons.Share,
                            onSecondaryRightClick = {
                                coroutineScope.launch { snackbarHostState.showSnackbar(sharePlaceholderMsg) }
                            },
                            footerLabel = stringResource(R.string.detail_report_issue),
                            footerIsDanger = false,
                            footerIcon = FitIcons.Flag,
                            onFooterClick = {
                                coroutineScope.launch { snackbarHostState.showSnackbar(reportPlaceholderMsg) }
                            },
                        )
                    } else {
                        DetailBottomActionsStack(
                            primaryLabel = stringResource(R.string.detail_add_to_diary),
                            primaryTag = "product_add_to_diary_button",
                            primaryEnabled = !isBusy,
                            onPrimaryClick = { showAddToDiarySheet = true },
                            secondaryLeftLabel = stringResource(R.string.detail_clone_to_mine),
                            secondaryLeftIcon = FitIcons.Copy,
                            secondaryLeftTag = "product_clone_button",
                            secondaryLeftEnabled = !isBusy && !uiState.isOwnedByCurrentUser,
                            onSecondaryLeftClick = { onEvent(ProductDetailEvent.Ui.CloneToMineClicked) },
                            secondaryMidLabel = stringResource(R.string.detail_publish),
                            secondaryMidIcon = FitIcons.Rocket,
                            secondaryMidTag = null,
                            secondaryMidEnabled = false,
                            onSecondaryMidClick = {},
                            secondaryRightLabel = stringResource(R.string.detail_share),
                            secondaryRightIcon = FitIcons.Share,
                            onSecondaryRightClick = {
                                coroutineScope.launch { snackbarHostState.showSnackbar(sharePlaceholderMsg) }
                            },
                            footerLabel = stringResource(R.string.detail_report_issue),
                            footerIsDanger = false,
                            footerIcon = FitIcons.Flag,
                            onFooterClick = {
                                coroutineScope.launch { snackbarHostState.showSnackbar(reportPlaceholderMsg) }
                            },
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }
    }

    if (showAddToDiarySheet) {
        val summary = buildString {
            append(uiState.portionWeightLabel)
            append(" · ")
            append(uiState.portionCaloriesLabel)
            uiState.portionPriceLabel?.let {
                append(" · ")
                append(it)
            }
        }
        AddToDiaryPickerSheet(
            itemTitle = uiState.title,
            portionSummary = summary,
            initialDateEpochMs = uiState.initialDateEpochMs,
            initialMealType = uiState.selectedMealType,
            onConfirm = { dateEpochMs, mealType ->
                showAddToDiarySheet = false
                onEvent(ProductDetailEvent.Ui.AddToDiaryConfirmed(dateEpochMs = dateEpochMs, mealType = mealType))
            },
            onDismiss = { showAddToDiarySheet = false },
        )
    }
}
