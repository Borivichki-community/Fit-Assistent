package dev.andre.nutritionist.android.ui.screens.productdetail

import androidx.activity.compose.BackHandler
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
import dev.andre.nutritionist.android.ui.components.rememberPhotoEditor
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.presentation.productdetail.ProductDetailEvent
import dev.andre.nutritionist.presentation.productdetail.ProductDetailNews
import dev.andre.nutritionist.presentation.productdetail.ProductDetailViewModel
import org.koin.androidx.compose.koinViewModel
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import dev.andre.nutritionist.android.ui.components.rememberAuthorBadge
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.android.ui.dialogs.rememberProblemReporter

@Composable
fun ProductDetailRoute(
    productId: ProductId? = null,
    isEditable: Boolean = false,
    mealRecordId: MealRecordId? = null,
    initialWeightGrams: Double? = null,
    mealType: MealType? = null,
    dateEpochMs: Long = 0L,
    isDiaryPreview: Boolean = false,
    planTarget: MealPlanPlacement? = null,
    onAddedToPlan: () -> Unit = {},
    onNavigateToAuthor: (UserId) -> Unit = {},
    onOpenProduct: (ProductId) -> Unit = {},
    onBackClick: () -> Unit = {},
    onCompletedAndReturn: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: ProductDetailViewModel = koinViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var initialized by rememberSaveable(productId?.raw, mealRecordId?.raw, isEditable) { mutableStateOf(false) }

    LaunchedEffect(productId, isEditable, mealRecordId, initialWeightGrams, mealType, dateEpochMs) {
        if (initialized) return@LaunchedEffect
        initialized = true
        viewModel.dispatch(
            ProductDetailEvent.Ui.Init(
                productId = productId,
                isEditable = isEditable,
                mealRecordId = mealRecordId,
                initialWeightGrams = initialWeightGrams,
                mealType = mealType,
                dateEpochMs = dateEpochMs,
            ),
        )
    }

    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                ProductDetailNews.Leave -> onBackClick()
                is ProductDetailNews.ShowSnackbar -> snackbarHostState.showSnackbar(news.message)
                is ProductDetailNews.DiaryEntryAdded -> onCompletedAndReturn()
                ProductDetailNews.AddedToPlans -> if (planTarget != null) onAddedToPlan()
                is ProductDetailNews.DiaryEntryUpdated -> onCompletedAndReturn()
                is ProductDetailNews.SavedAndUpdated -> Unit
                is ProductDetailNews.OpenProduct -> onOpenProduct(news.productId)
            }
        }
    }

    // Системная кнопка «Назад» тоже сохраняет изменения.
    BackHandler { viewModel.dispatch(ProductDetailEvent.Ui.BackRequested) }

    val photoEditor = rememberPhotoEditor(
        target = uiState.photoTarget,
        imageId = uiState.photo?.id,
        onChanged = { viewModel.dispatch(ProductDetailEvent.Ui.PhotoChanged(it)) },
        onMessage = { snackbarHostState.showSnackbar(it) },
    )

    val authorBadge = rememberAuthorBadge(
        authorId = uiState.foreignAuthorId,
        onOpenAuthor = onNavigateToAuthor,
    )

    val reportProblem = rememberProblemReporter(onMessage = { snackbarHostState.showSnackbar(it) })

    ProductDetailScreen(
        onReportClick = { reportProblem("product ${productId?.raw.orEmpty()}: ${uiState.title}") },
        author = authorBadge.badge,
        onAuthorClick = authorBadge.open,
        isPhotoBusy = photoEditor.isBusy,
        onPickPhoto = photoEditor.pick,
        onRemovePhoto = photoEditor.remove,
        isDiaryPreview = isDiaryPreview,
        planTarget = planTarget,
        isNewForDiary = productId == null && mealRecordId == null && mealType != null && planTarget == null,
        uiState = uiState,
        onEvent = viewModel::dispatch,
        onBackClick = { viewModel.dispatch(ProductDetailEvent.Ui.BackRequested) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}
