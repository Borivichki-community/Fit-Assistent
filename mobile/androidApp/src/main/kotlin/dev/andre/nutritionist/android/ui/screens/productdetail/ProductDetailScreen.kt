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
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.CardOwnershipNotice
import dev.andre.nutritionist.android.ui.components.DetailBottomActionsStack
import dev.andre.nutritionist.android.ui.components.DetailHeroCard
import dev.andre.nutritionist.android.ui.components.DetailNutritionMatrixSection
import dev.andre.nutritionist.android.ui.components.DetailTitleAndTagsHeader
import dev.andre.nutritionist.android.ui.components.DetailTopBar
import dev.andre.nutritionist.android.ui.components.DietTagSection
import dev.andre.nutritionist.android.ui.components.TagEditorSection
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.HeroPhoto
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.dialogs.AddToDiaryPickerSheet
import dev.andre.nutritionist.android.ui.dialogs.DetailPlanPickerDialog
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.productdetail.ProductDetailEvent
import dev.andre.nutritionist.presentation.productdetail.ProductDetailUiState
import kotlinx.coroutines.launch
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import dev.andre.nutritionist.presentation.publications.AuthorBadgeUiState
import dev.andre.nutritionist.android.ui.dialogs.ShareDishDialog
import dev.andre.nutritionist.android.ui.components.NutritionWarning

@Composable
fun ProductDetailScreen(
    uiState: ProductDetailUiState,
    isDiaryPreview: Boolean = false,
    /** Не null, когда блюдо выбирают для слота плана. */
    planTarget: MealPlanPlacement? = null,
    /** Карточка создаётся из слота дневника: главная кнопка добавляет её туда. */
    isNewForDiary: Boolean = false,
    onEvent: (ProductDetailEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    isPhotoBusy: Boolean = false,
    onPickPhoto: () -> Unit = {},
    onRemovePhoto: () -> Unit = {},
    author: AuthorBadgeUiState.Badge? = null,
    onAuthorClick: () -> Unit = {},
    onReportClick: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors
    val coroutineScope = rememberCoroutineScope()

    var showAddToDiarySheet by remember { mutableStateOf(false) }

    var showShare by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            DetailTopBar(
                title = stringResource(R.string.product_detail_screen_title),
                author = author,
                onAuthorClick = onAuthorClick,
                onBackClick = onBackClick,
                // Новую карточку галочка сохраняет и сразу кладёт туда, откуда её создавали.
                onQuickAddClick = when {
                    isDiaryPreview || isNewForDiary || (uiState.isCreateMode && planTarget != null) -> {
                        { onEvent(previewAddEvent(planTarget)) }
                    }
                    uiState.isCreateMode -> {
                        { onEvent(ProductDetailEvent.Ui.SaveClicked) }
                    }
                    else -> null
                },
                quickAddDescription = if (uiState.isCreateMode && planTarget == null && !isNewForDiary) {
                    R.string.common_save
                } else {
                    previewAddLabel(planTarget)
                },
                onShareClick = {
                    showShare = true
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
                        primaryBadgeText = uiState.pricePer100gLabel ?: uiState.per100gSummaryLabel,
                        primaryBadgeHighlight = uiState.pricePer100gLabel != null,
                        secondaryBadgeText = uiState.priceBasisLabel,
                        statusBadgeText = when {
                            uiState.isVerified -> stringResource(R.string.detail_system_badge)
                            uiState.isPublic -> stringResource(R.string.detail_published_badge).uppercase()
                            else -> stringResource(R.string.detail_private_badge)
                        },
                        isRecipe = false,
                        photo = HeroPhoto(
                            ref = uiState.photo,
                            isBusy = isPhotoBusy,
                            onPick = onPickPhoto.takeIf { uiState.photoTarget != null },
                            onRemove = onRemovePhoto.takeIf { uiState.photoTarget != null },
                            showSaveFirstHint = uiState.isPhotoAvailableAfterSave,
                        ),
                    )

                    // 2. Заголовок + Категория + единственное Избранное + точечное редактирование названия
                    DetailTitleAndTagsHeader(
                        overline = uiState.categoryOverline,
                        title = uiState.title,
                        isFavorite = uiState.isFavorite,
                        tags = uiState.tags,
                        onToggleFavorite = { onEvent(ProductDetailEvent.Ui.ToggleFavorite) },
                        favoriteButtonTag = "product_favorite_button",
                        isEditingTitle = uiState.isEditable,
                        editableTitleContent = {
                            ProductTitleEditorCard(uiState = uiState, onEvent = onEvent)
                        },
                    )

                    CardOwnershipNotice(
                        notice = uiState.ownershipNotice,
                        hasOwnCopy = uiState.hasOwnCopy,
                        canMakeOwnCopy = uiState.canMakeOwnCopy,
                        isEnabled = !content.isSaving,
                        onOpenOwnCopy = { onEvent(ProductDetailEvent.Ui.OpenOwnCopyClicked) },
                        onMakeOwnCopy = { onEvent(ProductDetailEvent.Ui.CloneToMineClicked) },
                    )

                    uiState.nutritionWarning?.let { NutritionWarning(it) }

                    ProductPortionCard(uiState = uiState, onEvent = onEvent)

                    // 3. Значения на 100 г и отдельная правка цены / единицы
                    ProductBasisCard(
                        per100gSummaryLabel = uiState.per100gSummaryLabel,
                        isEditable = uiState.isEditable,
                        priceEditorContent = {
                            ProductPriceEditorCard(uiState = uiState, onEvent = onEvent)
                        },
                    )

                    // 4. Пищевая ценность (КБЖУ) 2x2 матрица + правка ТОЛЬКО КБЖУ при нажатии «Изменить»
                    DetailNutritionMatrixSection(
                        matrix = uiState.nutritionMatrix,
                        actionButtonLabel = null,
                        onActionClick = null,
                    )

                    if (uiState.isEditable) {
                        ProductNutritionEditorCard(uiState = uiState, onEvent = onEvent)
                    }

                    DietTagSection(
                        options = uiState.tagOptions,
                        onToggle = { onEvent(ProductDetailEvent.Ui.DietTagToggled(it)) },
                    )

                    TagEditorSection(
                        editor = uiState.tagEditor,
                        onInputChange = { onEvent(ProductDetailEvent.Ui.TagInputChanged(it)) },
                        onAdd = { onEvent(ProductDetailEvent.Ui.CustomTagAdded) },
                        onRemove = { onEvent(ProductDetailEvent.Ui.CustomTagRemoved(it)) },
                        onToggleAuto = { onEvent(ProductDetailEvent.Ui.AutoTagToggled(it)) },
                    )

                    // 5. Описание продукта + правка ТОЛЬКО описания, производителя и штрихкода
                    ProductDescriptionSection(
                        uiState = uiState,
                        isEditingMetadata = uiState.isEditable,
                        onEvent = onEvent,
                        onVerifyBarcode = {
                            val code = uiState.barcode.ifBlank { "—" }
                            coroutineScope.launch { snackbarHostState.showSnackbar("Штрихкод: $code") }
                        },
                    )

                    // 6. Нижний стек CTA кнопок
                    val isBusy = content.isSaving || content.isPublishing || content.isLoggingToDiary
                    if (isDiaryPreview) {
                        Button(
                            onClick = { onEvent(previewAddEvent(planTarget)) },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().testTag("product_confirm_diary_preview"),
                        ) {
                            Text(stringResource(previewAddLabel(planTarget)))
                        }
                    } else if (uiState.isEditable) {
                        if (uiState.canPlanDiaryEntry) {
                            TextButton(
                                onClick = { onEvent(ProductDetailEvent.Ui.OpenPlans) },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().testTag("product_diary_add_to_plans"),
                            ) { Text(stringResource(R.string.detail_add_to_plans)) }
                        }
                        DetailBottomActionsStack(
                            primaryLabel = stringResource(
                                when {
                                    uiState.isDiaryEditMode -> R.string.common_done
                                    planTarget != null -> R.string.add_to_plan_confirm
                                    isNewForDiary -> R.string.add_to_diary_confirm
                                    else -> R.string.detail_add_to_plans
                                },
                            ),
                            primaryTag = if (uiState.isDiaryEditMode) "product_save_button" else "product_add_to_plans_button",
                            primaryEnabled = !isBusy,
                            onPrimaryClick = {
                                onEvent(
                                    when {
                                        uiState.isDiaryEditMode -> ProductDetailEvent.Ui.SaveClicked
                                        planTarget != null -> ProductDetailEvent.Ui.AddToPlansConfirmed(planTarget)
                                        isNewForDiary -> ProductDetailEvent.Ui.AddToDiaryClicked
                                        else -> ProductDetailEvent.Ui.OpenPlans
                                    },
                                )
                            },
                            secondaryLeftLabel = stringResource(R.string.detail_clone_to_mine),
                            secondaryLeftIcon = FitIcons.Document,
                            secondaryLeftTag = "product_add_to_diary_button",
                            secondaryLeftEnabled = !isBusy,
                            onSecondaryLeftClick = { showAddToDiarySheet = true },
                            secondaryMidLabel = stringResource(
                                when {
                                    !uiState.isPublic -> R.string.detail_publish
                                    uiState.isOwnedByCurrentUser -> R.string.detail_unpublish
                                    else -> R.string.detail_published_badge
                                },
                            ),
                            secondaryMidIcon = FitIcons.Rocket,
                            secondaryMidTag = if (uiState.isPublic) "product_unpublish_button" else "product_publish_button",
                            secondaryMidEnabled = !isBusy && uiState.canPublish &&
                                (!uiState.isPublic || uiState.isOwnedByCurrentUser),
                            onSecondaryMidClick = {
                                onEvent(
                                    if (uiState.isPublic) ProductDetailEvent.Ui.UnpublishClicked else ProductDetailEvent.Ui.PublishClicked,
                                )
                            },
                            secondaryRightLabel = stringResource(R.string.detail_share),
                            secondaryRightIcon = FitIcons.Share,
                            onSecondaryRightClick = {
                                showShare = true
                            },
                            footerLabel = stringResource(R.string.detail_report_issue),
                            footerIsDanger = false,
                            footerIcon = FitIcons.Flag,
                            onFooterClick = {
                                onReportClick()
                            },
                        )
                    } else {
                        DetailBottomActionsStack(
                            primaryLabel = stringResource(R.string.detail_add_to_plans),
                            primaryTag = "product_add_to_plans_button",
                            primaryEnabled = !isBusy,
                            onPrimaryClick = { onEvent(ProductDetailEvent.Ui.OpenPlans) },
                            secondaryLeftLabel = stringResource(R.string.detail_clone_to_mine),
                            secondaryLeftIcon = FitIcons.Copy,
                            secondaryLeftTag = "product_add_to_diary_button",
                            secondaryLeftEnabled = !isBusy,
                            onSecondaryLeftClick = { showAddToDiarySheet = true },
                            secondaryMidLabel = stringResource(
                                when {
                                    !uiState.isPublic -> R.string.detail_publish
                                    uiState.isOwnedByCurrentUser -> R.string.detail_unpublish
                                    else -> R.string.detail_published_badge
                                },
                            ),
                            secondaryMidIcon = FitIcons.Rocket,
                            secondaryMidTag = if (uiState.isPublic) "product_unpublish_button" else null,
                            secondaryMidEnabled = !isBusy && uiState.isPublic && uiState.isOwnedByCurrentUser,
                            onSecondaryMidClick = { onEvent(ProductDetailEvent.Ui.UnpublishClicked) },
                            secondaryRightLabel = stringResource(R.string.detail_share),
                            secondaryRightIcon = FitIcons.Share,
                            onSecondaryRightClick = {
                                showShare = true
                            },
                            footerLabel = stringResource(R.string.detail_report_issue),
                            footerIsDanger = false,
                            footerIcon = FitIcons.Flag,
                            onFooterClick = {
                                onReportClick()
                            },
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }
    }

    val share = uiState.share
    if (showShare && share != null) {
        ShareDishDialog(share = share, onDismiss = { showShare = false })
    }

    DetailPlanPickerDialog(
        picker = uiState.planPicker,
        initialMeal = uiState.selectedMealType,
        busy = (uiState.content as? ProductDetailUiState.Content.Ready)?.isSaving == true,
        onConfirm = { onEvent(ProductDetailEvent.Ui.AddToPlansConfirmed(it)) },
        onRetry = { onEvent(ProductDetailEvent.Ui.OpenPlans) },
        onDismiss = { onEvent(ProductDetailEvent.Ui.ClosePlans) },
    )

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
            onConfirm = { datesEpochMs, mealType ->
                showAddToDiarySheet = false
                onEvent(ProductDetailEvent.Ui.AddToDiaryConfirmed(
                    dateEpochMs = datesEpochMs.first(),
                    mealType = mealType,
                    additionalDatesEpochMs = datesEpochMs.drop(1),
                ))
            },
            onDismiss = { showAddToDiarySheet = false },
        )
    }
}

private fun previewAddEvent(planTarget: MealPlanPlacement?): ProductDetailEvent.Ui =
    if (planTarget == null) ProductDetailEvent.Ui.AddToDiaryClicked
    else ProductDetailEvent.Ui.AddToPlansConfirmed(planTarget)

private fun previewAddLabel(planTarget: MealPlanPlacement?): Int =
    if (planTarget == null) R.string.add_to_diary_confirm else R.string.add_to_plan_confirm
