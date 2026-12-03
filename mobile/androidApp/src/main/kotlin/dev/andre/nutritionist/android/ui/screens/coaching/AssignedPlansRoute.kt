package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.assignedplans.AssignedPlansEvent
import dev.andre.nutritionist.presentation.assignedplans.AssignedPlansNews
import dev.andre.nutritionist.presentation.assignedplans.AssignedPlansViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
fun AssignedPlansRoute(
    userId: UserId,
    onBackClick: () -> Unit,
    onBrowseMenus: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AssignedPlansViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(userId) {
        viewModel.dispatch(AssignedPlansEvent.Ui.Load(userId))
    }

    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is AssignedPlansNews.ShowSnackbar -> snackbarHostState.showSnackbar(news.message)
            }
        }
    }

    AssignedPlansScreen(
        state = state,
        onEvent = viewModel::dispatch,
        onBackClick = onBackClick,
        onBrowseMenus = onBrowseMenus,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
    )
}
