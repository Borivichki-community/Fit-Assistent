package dev.andre.nutritionist.android.ui.screens.publications

import dev.andre.nutritionist.android.ui.dialogs.rememberProblemReporter
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.ui.screens.coaching.CoachOfferRoute
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.publications.AuthorPageEvent
import dev.andre.nutritionist.presentation.publications.AuthorPageNews
import dev.andre.nutritionist.presentation.publications.AuthorPageViewModel
import dev.andre.nutritionist.presentation.publications.PublicationRef
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
fun AuthorRoute(
    authorId: UserId,
    onBackClick: () -> Unit,
    onOpen: (PublicationRef) -> Unit,
    viewModel: AuthorPageViewModel = koinViewModel(),
    authRepository: AuthRepository = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(authorId) {
        viewModel.dispatch(AuthorPageEvent.Ui.Load(authorId, authRepository.getUserId()))
    }
    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is AuthorPageNews.ShowMessage -> snackbarHostState.showSnackbar(news.message)
            }
        }
    }

    val reportProblem = rememberProblemReporter(onMessage = { snackbarHostState.showSnackbar(it) })

    AuthorScreen(
        state = state,
        onReportClick = { name -> reportProblem("user ${authorId.raw}: $name") },
        onEvent = viewModel::dispatch,
        onBackClick = onBackClick,
        onOpen = onOpen,
        snackbarHostState = snackbarHostState,
        coachOffer = { CoachOfferRoute(authorId, authRepository.getUserId(), snackbarHostState) },
    )
}
