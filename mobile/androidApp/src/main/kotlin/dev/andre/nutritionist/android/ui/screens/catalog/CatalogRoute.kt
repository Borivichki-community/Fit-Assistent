package dev.andre.nutritionist.android.ui.screens.catalog

import dev.andre.nutritionist.domain.model.UserId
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
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.presentation.catalog.CatalogEvent
import dev.andre.nutritionist.presentation.catalog.CatalogLaunchMode
import dev.andre.nutritionist.presentation.catalog.CatalogNews
import dev.andre.nutritionist.presentation.catalog.CatalogTab
import dev.andre.nutritionist.presentation.catalog.CatalogViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
fun CatalogRoute(
    mode: CatalogLaunchMode = CatalogLaunchMode.Browse,
    initialTab: CatalogTab = CatalogTab.ALL_DISHES,
    onBackClick: (() -> Unit)? = null,
    onDestinationSelected: (AppDestination) -> Unit = {},
    onNavigateToProductDetail: (productId: ProductId?, isEditable: Boolean, mealType: MealType?, dateEpochMs: Long) -> Unit = { _, _, _, _ -> },
    onNavigateToRecipeDetail: (recipeId: RecipeId?, isEditable: Boolean, mealType: MealType?, dateEpochMs: Long) -> Unit = { _, _, _, _ -> },
    onIngredientPicked: (Product) -> Unit = {},
    onNavigateToAuthor: (UserId) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: CatalogViewModel = koinViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var initialized by rememberSaveable(mode.toString(), initialTab) { mutableStateOf(false) }

    LaunchedEffect(mode, initialTab) {
        if (initialized) return@LaunchedEffect
        initialized = true
        viewModel.dispatch(CatalogEvent.Ui.Init(mode = mode, initialTab = initialTab))
    }

    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is CatalogNews.NavigateToProductDetail ->
                    onNavigateToProductDetail(news.productId, news.isEditable, news.mealType, news.dateEpochMs)
                is CatalogNews.NavigateToRecipeDetail ->
                    onNavigateToRecipeDetail(news.recipeId, news.isEditable, news.mealType, news.dateEpochMs)
                CatalogNews.NavigateToCreateRecipe ->
                    onNavigateToRecipeDetail(null, true, null, 0L)
                CatalogNews.NavigateToCreateProduct ->
                    onNavigateToProductDetail(null, true, null, 0L)
                is CatalogNews.IngredientPicked -> onIngredientPicked(news.product)
                is CatalogNews.NavigateToAuthor -> onNavigateToAuthor(news.authorId)
                is CatalogNews.ShowSnackbar -> snackbarHostState.showSnackbar(news.message)
            }
        }
    }

    CatalogScreen(
        uiState = uiState,
        onEvent = viewModel::dispatch,
        onBackClick = onBackClick,
        onDestinationSelected = onDestinationSelected,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}
