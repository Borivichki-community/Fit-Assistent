package dev.andre.nutritionist.android.ui.screens.recipedetail

import androidx.compose.material3.SnackbarDuration
import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.rememberPhotoEditor
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailEvent
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailNews
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailViewModel
import org.koin.androidx.compose.koinViewModel
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import dev.andre.nutritionist.android.ui.components.rememberAuthorBadge
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.android.ui.dialogs.rememberProblemReporter

@Composable
fun RecipeDetailRoute(
    recipeId: RecipeId? = null,
    isEditable: Boolean = false,
    mealRecordId: MealRecordId? = null,
    initialWeightGrams: Double? = null,
    mealType: MealType? = null,
    dateEpochMs: Long = 0L,
    isDiaryPreview: Boolean = false,
    planTarget: MealPlanPlacement? = null,
    onAddedToPlan: () -> Unit = {},
    pickedIngredient: Product? = null,
    onPickedIngredientConsumed: () -> Unit = {},
    onNavigateToIngredient: (ProductId) -> Unit = {},
    onNavigateToPickIngredient: () -> Unit = {},
    onNavigateToAuthor: (UserId) -> Unit = {},
    onOpenRecipe: (RecipeId) -> Unit = {},
    onBackClick: () -> Unit = {},
    onCompletedAndReturn: () -> Unit = {},
    onDiaryRecordDeleted: (MealRecord?) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: RecipeDetailViewModel = koinViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.common_undo)
    var initialized by rememberSaveable(recipeId?.raw, mealRecordId?.raw, isEditable) { mutableStateOf(false) }

    LaunchedEffect(recipeId, isEditable, mealRecordId, initialWeightGrams, mealType, dateEpochMs) {
        if (initialized) return@LaunchedEffect
        initialized = true
        viewModel.dispatch(
            RecipeDetailEvent.Ui.Init(
                recipeId = recipeId,
                isEditable = isEditable,
                mealRecordId = mealRecordId,
                initialWeightGrams = initialWeightGrams,
                mealType = mealType,
                dateEpochMs = dateEpochMs,
            ),
        )
    }

    LaunchedEffect(pickedIngredient) {
        if (pickedIngredient != null) {
            viewModel.dispatch(RecipeDetailEvent.Ui.IngredientAdded(pickedIngredient))
            onPickedIngredientConsumed()
        }
    }

    LaunchedEffect(viewModel, undoLabel) {
        viewModel.news.collect { news ->
            when (news) {
                is RecipeDetailNews.NavigateToIngredient -> onNavigateToIngredient(news.productId)
                RecipeDetailNews.NavigateToPickIngredient -> onNavigateToPickIngredient()
                RecipeDetailNews.Leave -> onBackClick()
                is RecipeDetailNews.ShowSnackbar -> snackbarHostState.showSnackbar(news.message)
                is RecipeDetailNews.ShowUndoRemoveIngredient -> {
                    val result = snackbarHostState.showSnackbar(
                        message = news.message,
                        actionLabel = undoLabel,
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.dispatch(RecipeDetailEvent.Ui.UndoRemoveIngredient)
                    }
                }
                is RecipeDetailNews.DiaryEntryAdded -> onCompletedAndReturn()
                RecipeDetailNews.AddedToPlans -> if (planTarget != null) onAddedToPlan()
                is RecipeDetailNews.DiaryEntryUpdated -> onCompletedAndReturn()
                is RecipeDetailNews.DiaryEntryDeleted -> {
                    onDiaryRecordDeleted(news.deletedRecord)
                    onCompletedAndReturn()
                }
                is RecipeDetailNews.SavedAndUpdated -> Unit
                is RecipeDetailNews.OpenRecipe -> onOpenRecipe(news.recipeId)
            }
        }
    }

    // Системная кнопка «Назад» тоже сохраняет изменения.
    BackHandler { viewModel.dispatch(RecipeDetailEvent.Ui.BackRequested) }

    val photoEditor = rememberPhotoEditor(
        target = uiState.photoTarget,
        imageId = uiState.photo?.id,
        onChanged = { viewModel.dispatch(RecipeDetailEvent.Ui.PhotoChanged(it)) },
        onMessage = { snackbarHostState.showSnackbar(it) },
    )

    val authorBadge = rememberAuthorBadge(
        authorId = uiState.foreignAuthorId,
        onOpenAuthor = onNavigateToAuthor,
    )

    val reportProblem = rememberProblemReporter(onMessage = { snackbarHostState.showSnackbar(it) })

    RecipeDetailScreen(
        onReportClick = { reportProblem("recipe ${recipeId?.raw.orEmpty()}: ${uiState.title}") },
        author = authorBadge.badge,
        onAuthorClick = authorBadge.open,
        isPhotoBusy = photoEditor.isBusy,
        onPickPhoto = photoEditor.pick,
        onRemovePhoto = photoEditor.remove,
        isDiaryPreview = isDiaryPreview,
        planTarget = planTarget,
        isNewForDiary = recipeId == null && mealRecordId == null && mealType != null && planTarget == null,
        uiState = uiState,
        onEvent = viewModel::dispatch,
        onBackClick = { viewModel.dispatch(RecipeDetailEvent.Ui.BackRequested) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}
