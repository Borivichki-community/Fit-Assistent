package dev.andre.nutritionist.android.ui.screens.recipedetail

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailEvent
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailNews
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
fun RecipeDetailRoute(
    recipeId: RecipeId? = null,
    isEditable: Boolean = false,
    mealRecordId: MealRecordId? = null,
    initialWeightGrams: Double? = null,
    mealType: MealType? = null,
    dateEpochMs: Long = 0L,
    pickedIngredient: Product? = null,
    onPickedIngredientConsumed: () -> Unit = {},
    onNavigateToPickIngredient: () -> Unit = {},
    onBackClick: () -> Unit = {},
    onCompletedAndReturn: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: RecipeDetailViewModel = koinViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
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

    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                RecipeDetailNews.NavigateToPickIngredient -> onNavigateToPickIngredient()
                is RecipeDetailNews.ShowSnackbar -> snackbarHostState.showSnackbar(news.message)
                is RecipeDetailNews.DiaryEntryAdded -> onCompletedAndReturn()
                is RecipeDetailNews.DiaryEntryUpdated -> onCompletedAndReturn()
                RecipeDetailNews.DiaryEntryDeleted -> onCompletedAndReturn()
                is RecipeDetailNews.SavedAndUpdated -> Unit
            }
        }
    }

    RecipeDetailScreen(
        uiState = uiState,
        onEvent = viewModel::dispatch,
        onBackClick = onBackClick,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}
