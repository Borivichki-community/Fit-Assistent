package dev.andre.nutritionist.android.ui.screens.publications

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.presentation.publications.MyPublicationsEvent
import dev.andre.nutritionist.presentation.publications.MyPublicationsNews
import dev.andre.nutritionist.presentation.publications.MyPublicationsViewModel
import dev.andre.nutritionist.presentation.publications.PublicationRef
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
fun MyPublicationsRoute(
    onBackClick: () -> Unit,
    onOpen: (PublicationRef) -> Unit,
    viewModel: MyPublicationsViewModel = koinViewModel(),
    authRepository: AuthRepository = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Выполняется и при возврате из карточки, где публикацию могли изменить.
    LaunchedEffect(Unit) {
        authRepository.getUserId()?.let { viewModel.dispatch(MyPublicationsEvent.Ui.Load(it)) }
    }
    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is MyPublicationsNews.ShowMessage -> snackbarHostState.showSnackbar(news.message)
            }
        }
    }

    MyPublicationsScreen(
        state = state,
        onEvent = viewModel::dispatch,
        onBackClick = onBackClick,
        onOpen = onOpen,
        snackbarHostState = snackbarHostState,
    )
}
