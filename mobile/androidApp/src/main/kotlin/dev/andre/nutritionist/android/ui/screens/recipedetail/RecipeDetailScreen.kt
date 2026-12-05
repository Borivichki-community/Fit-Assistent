package dev.andre.nutritionist.android.ui.screens.recipedetail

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
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailEvent
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailUiState
import kotlinx.coroutines.launch
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import dev.andre.nutritionist.presentation.publications.AuthorBadgeUiState
import dev.andre.nutritionist.android.ui.dialogs.ShareDishDialog
import dev.andre.nutritionist.android.ui.components.NutritionWarning

@Composable
fun RecipeDetailScreen(
    uiState: RecipeDetailUiState,
    isDiaryPreview: Boolean = false,
    /** Не null, когда блюдо выбирают для слота плана. */
    planTarget: MealPlanPlacement? = null,
    /** Карточка создаётся из слота дневника: главная кнопка добавляет её туда. */
    isNewForDiary: Boolean = false,
    onEvent: (RecipeDetailEvent.Ui) -> Unit,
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
                title = stringResource(R.string.recipe_detail_screen_title),
                author = author,
                onAuthorClick = onAuthorClick,
                onBackClick = onBackClick,
                // Новую карточку галочка сохраняет и сразу кладёт туда, откуда её создавали.
                onQuickAddClick = when {
                    isDiaryPreview || isNewForDiary || (uiState.isCreateMode && planTarget != null) -> {
                        { onEvent(previewAddEvent(planTarget)) }
                    }
                    uiState.isCreateMode -> {
                        { onEvent(RecipeDetailEvent.Ui.SaveClicked) }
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
            RecipeDetailUiState.Content.Loading -> {
                LoadingContent(modifier = Modifier.fillMaxSize().padding(innerPadding))
            }

            is RecipeDetailUiState.Content.Error -> {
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
                    TextButton(onClick = { onEvent(RecipeDetailEvent.Ui.Retry) }) {
                        Text(stringResource(R.string.retry_button))
                    }
                }
            }

            is RecipeDetailUiState.Content.Ready -> {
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

                    // 1. Hero Photo Card (без дублирования количества порций — показываем вес и стоимость)
                    DetailHeroCard(
                        primaryBadgeText = uiState.portionWeightLabel,
                        primaryBadgeHighlight = false,
                        secondaryBadgeText = uiState.portionCostLabel,
                        statusBadgeText = when {
                            uiState.isSystem -> stringResource(R.string.detail_system_badge)
                            uiState.isPublic -> stringResource(R.string.detail_published_badge)
                            else -> stringResource(R.string.detail_private_badge)
                        },
                        isRecipe = true,
                        photo = HeroPhoto(
                            ref = uiState.photo,
                            isBusy = isPhotoBusy,
                            onPick = onPickPhoto.takeIf { uiState.photoTarget != null },
                            onRemove = onRemovePhoto.takeIf { uiState.photoTarget != null },
                            showSaveFirstHint = uiState.isPhotoAvailableAfterSave,
                        ),
                    )

                    // 2. Заголовок + Карандаш ТОЛЬКО для названия и категории приёма пищи + Единственный лайк
                    DetailTitleAndTagsHeader(
                        overline = uiState.headerOverline,
                        title = uiState.headerTitle,
                        isFavorite = uiState.isFavorite,
                        tags = uiState.tags,
                        onToggleFavorite = { onEvent(RecipeDetailEvent.Ui.ToggleFavorite) },
                        favoriteButtonTag = "recipe_favorite_button",
                        isEditingTitle = uiState.isEditable,
                        editableTitleContent = {
                            RecipeTitleAndMealEditorCard(uiState = uiState, onEvent = onEvent)
                        },
                    )

                    CardOwnershipNotice(
                        notice = uiState.ownershipNotice,
                        hasOwnCopy = uiState.hasOwnCopy,
                        canMakeOwnCopy = uiState.canMakeOwnCopy,
                        isEnabled = !content.isSaving,
                        onOpenOwnCopy = { onEvent(RecipeDetailEvent.Ui.OpenOwnCopyClicked) },
                        onMakeOwnCopy = { onEvent(RecipeDetailEvent.Ui.ForkToMineClicked) },
                    )

                    uiState.nutritionWarning?.let { NutritionWarning(it) }

                    // 3. Карточка размера порции (и правка кол-ва порций при нажатии Ред. внутри плажки)
                    RecipePortionStepperCard(
                        portionSummaryLabel = uiState.portionSummaryLabel,
                        multiplierLabel = uiState.portionMultiplierLabel,
                        unitPriceLabel = uiState.portionUnitPriceLabel,
                        onDecrement = { onEvent(RecipeDetailEvent.Ui.PortionDelta(-0.5)) },
                        onIncrement = { onEvent(RecipeDetailEvent.Ui.PortionDelta(0.5)) },
                    )

                    // 4. Пищевая ценность (КБЖУ) 2x2 — в рецепте считается ТОЛЬКО из ингредиентов (без ручной правки!)
                    DetailNutritionMatrixSection(
                        matrix = uiState.nutritionMatrix,
                        actionButtonLabel = null,
                        onActionClick = null,
                    )

                    // 5. Состав и ингредиенты (точечная правка граммовок и добавление продуктов)
                    RecipeIngredientsCard(
                        ingredients = uiState.ingredients,
                        ingredientsCountLabel = uiState.ingredientsCountLabel,
                        isEditable = uiState.isEditable,
                        onIngredientClick = { onEvent(RecipeDetailEvent.Ui.IngredientClicked(it.id)) },
                        onWeightDelta = { ing, delta ->
                            onEvent(
                                RecipeDetailEvent.Ui.IngredientWeightChanged(
                                    ingredientId = ing.id,
                                    weightGrams = ing.weightGrams + delta,
                                ),
                            )
                        },
                        onRemove = { ing ->
                            onEvent(RecipeDetailEvent.Ui.IngredientRemoved(ing.id))
                        },
                        onAddClick = { onEvent(RecipeDetailEvent.Ui.AddIngredientClicked) },
                    )

                    DietTagSection(
                        options = uiState.tagOptions,
                        onToggle = { onEvent(RecipeDetailEvent.Ui.DietTagToggled(it)) },
                    )

                    TagEditorSection(
                        editor = uiState.tagEditor,
                        onInputChange = { onEvent(RecipeDetailEvent.Ui.TagInputChanged(it)) },
                        onAdd = { onEvent(RecipeDetailEvent.Ui.CustomTagAdded) },
                        onRemove = { onEvent(RecipeDetailEvent.Ui.CustomTagRemoved(it)) },
                        onToggleAuto = { onEvent(RecipeDetailEvent.Ui.AutoTagToggled(it)) },
                    )

                    // 6. Рецепт и приготовление (ТОЛЬКО описание, время готовки и шаги!)
                    RecipeCookingStepsCard(
                        cookingTimeLabel = uiState.cookingTimeLabel,
                        description = uiState.description,
                        steps = uiState.cookingSteps,
                        isEditingMetadata = uiState.isEditable,
                        editableContent = {
                            RecipeCookingOnlyEditorSection(uiState = uiState, onEvent = onEvent)
                        },
                    )

                    // 7. Нижний стек CTA кнопок
                    val isBusy = content.isSaving || content.isPublishing || content.isLoggingToDiary
                    if (isDiaryPreview) {
                        Button(
                            onClick = { onEvent(previewAddEvent(planTarget)) },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().testTag("recipe_confirm_diary_preview"),
                        ) {
                            Text(stringResource(previewAddLabel(planTarget)))
                        }
                    } else if (uiState.isEditable) {
                        if (uiState.canPlanDiaryEntry) {
                            TextButton(
                                onClick = { onEvent(RecipeDetailEvent.Ui.OpenPlans) },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().testTag("recipe_diary_add_to_plans"),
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
                            primaryTag = if (uiState.isDiaryEditMode) "recipe_save_button" else "recipe_add_to_plans_button",
                            primaryEnabled = !isBusy,
                            onPrimaryClick = {
                                onEvent(
                                    when {
                                        uiState.isDiaryEditMode -> RecipeDetailEvent.Ui.SaveClicked
                                        planTarget != null -> RecipeDetailEvent.Ui.AddToPlansConfirmed(planTarget)
                                        isNewForDiary -> RecipeDetailEvent.Ui.AddToDiaryClicked
                                        else -> RecipeDetailEvent.Ui.OpenPlans
                                    },
                                )
                            },
                            secondaryLeftLabel = stringResource(R.string.detail_clone_to_mine),
                            secondaryLeftIcon = FitIcons.Document,
                            secondaryLeftTag = "recipe_add_to_diary_button",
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
                            secondaryMidTag = if (uiState.isPublic) "recipe_unpublish_button" else "recipe_publish_button",
                            secondaryMidEnabled = !isBusy && uiState.canPublish &&
                                (!uiState.isPublic || uiState.isOwnedByCurrentUser),
                            onSecondaryMidClick = {
                                onEvent(
                                    if (uiState.isPublic) RecipeDetailEvent.Ui.UnpublishClicked else RecipeDetailEvent.Ui.PublishClicked,
                                )
                            },
                            secondaryRightLabel = stringResource(R.string.detail_share),
                            secondaryRightIcon = FitIcons.Share,
                            onSecondaryRightClick = {
                                showShare = true
                            },
                            footerLabel = if (uiState.isDiaryEditMode) {
                                stringResource(R.string.detail_delete_from_diary)
                            } else {
                                stringResource(R.string.detail_report_issue)
                            },
                            footerIsDanger = uiState.isDiaryEditMode,
                            footerIcon = if (uiState.isDiaryEditMode) FitIcons.Trash else FitIcons.Flag,
                            onFooterClick = {
                                if (uiState.isDiaryEditMode) {
                                    onEvent(RecipeDetailEvent.Ui.DeleteFromDiaryClicked)
                                } else {
                                    onReportClick()
                                }
                            },
                        )
                    } else {
                        DetailBottomActionsStack(
                            primaryLabel = stringResource(R.string.detail_add_to_plans),
                            primaryTag = "recipe_add_to_plans_button",
                            primaryEnabled = !isBusy,
                            onPrimaryClick = { onEvent(RecipeDetailEvent.Ui.OpenPlans) },
                            secondaryLeftLabel = stringResource(R.string.detail_clone_to_mine),
                            secondaryLeftIcon = FitIcons.Copy,
                            secondaryLeftTag = "recipe_fork_button",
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
                            secondaryMidTag = if (uiState.isPublic) "recipe_unpublish_button" else null,
                            secondaryMidEnabled = !isBusy && uiState.isPublic && uiState.isOwnedByCurrentUser,
                            onSecondaryMidClick = { onEvent(RecipeDetailEvent.Ui.UnpublishClicked) },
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
        busy = (uiState.content as? RecipeDetailUiState.Content.Ready)?.isSaving == true,
        onConfirm = { onEvent(RecipeDetailEvent.Ui.AddToPlansConfirmed(it)) },
        onRetry = { onEvent(RecipeDetailEvent.Ui.OpenPlans) },
        onDismiss = { onEvent(RecipeDetailEvent.Ui.ClosePlans) },
    )

    if (showAddToDiarySheet) {
        val summary = buildString {
            append(uiState.portionWeightLabel)
            append(" · ")
            append(uiState.portionCaloriesLabel)
            uiState.portionCostLabel?.let {
                append(" · ")
                append(it)
            }
        }
        AddToDiaryPickerSheet(
            itemTitle = uiState.headerTitle,
            portionSummary = summary,
            initialDateEpochMs = uiState.initialDateEpochMs,
            initialMealType = uiState.selectedMealType,
            onConfirm = { datesEpochMs, mealType ->
                showAddToDiarySheet = false
                onEvent(RecipeDetailEvent.Ui.AddToDiaryConfirmed(
                    dateEpochMs = datesEpochMs.first(),
                    mealType = mealType,
                    additionalDatesEpochMs = datesEpochMs.drop(1),
                ))
            },
            onDismiss = { showAddToDiarySheet = false },
        )
    }
}

private fun previewAddEvent(planTarget: MealPlanPlacement?): RecipeDetailEvent.Ui =
    if (planTarget == null) RecipeDetailEvent.Ui.AddToDiaryClicked
    else RecipeDetailEvent.Ui.AddToPlansConfirmed(planTarget)

private fun previewAddLabel(planTarget: MealPlanPlacement?): Int =
    if (planTarget == null) R.string.add_to_diary_confirm else R.string.add_to_plan_confirm
