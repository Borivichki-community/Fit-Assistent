package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.ui.screens.progress.ClientProgressRoute
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.coaching.ClientDiaryEvent
import dev.andre.nutritionist.presentation.coaching.ClientDiaryNews
import dev.andre.nutritionist.presentation.coaching.ClientDiaryViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
fun ClientDiaryRoute(
    coachId: UserId,
    studentId: UserId,
    onBackClick: () -> Unit,
    onNavigateToMealPlans: () -> Unit,
    modifier: Modifier = Modifier,
    openAssign: Boolean = false,
    onOpenRecipe: (RecipeId) -> Unit = {},
    onOpenProduct: (ProductId) -> Unit = {},
    viewModel: ClientDiaryViewModel = koinViewModel(key = studentId.raw),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(coachId, studentId) {
        viewModel.dispatch(ClientDiaryEvent.Ui.Load(coachId, studentId, openAssign))
    }

    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is ClientDiaryNews.ShowSnackbar -> snackbarHostState.showSnackbar(news.message)
                is ClientDiaryNews.OpenRecipe -> onOpenRecipe(news.id)
                is ClientDiaryNews.OpenProduct -> onOpenProduct(news.id)
                ClientDiaryNews.OpenPlans -> onNavigateToMealPlans()
            }
        }
    }

    ClientDiaryScreen(
        state = state,
        onEvent = viewModel::dispatch,
        onBackClick = onBackClick,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
        progress = { ClientProgressRoute(studentId) },
    )
}
