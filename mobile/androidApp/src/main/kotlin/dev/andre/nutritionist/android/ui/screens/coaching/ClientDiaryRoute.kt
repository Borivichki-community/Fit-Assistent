package dev.andre.nutritionist.android.ui.screens.coaching

import dev.andre.nutritionist.presentation.coaching.ClientEntryEvent
import dev.andre.nutritionist.presentation.coaching.ClientEntryNews
import dev.andre.nutritionist.presentation.coaching.ClientEntryViewModel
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.presentation.coaching.ClientEntryTarget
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
    entryViewModel: ClientEntryViewModel = koinViewModel(key = "entry_${studentId.raw}"),
) {
    val entry by entryViewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(entryViewModel) {
        entryViewModel.news.collect { news ->
            when (news) {
                is ClientEntryNews.Done -> viewModel.dispatch(ClientDiaryEvent.Ui.EntriesChanged(news.message))
            }
        }
    }
    var menuTarget by remember { mutableStateOf<ClientEntryTarget?>(null) }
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
                // Новая запись начинается с меню «+», как в дневнике; правка записи открывает форму сразу.
                is ClientDiaryNews.EditEntry ->
                    if (news.target.record == null) menuTarget = news.target else entryViewModel.dispatch(ClientEntryEvent.Ui.Open(news.target))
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
    menuTarget?.let { target ->
        CoachAddMenuSheet(
            title = stringResource(target.mealType.coachAddTitle()),
            onDismiss = { menuTarget = null },
            onChoice = { choice ->
                menuTarget = null
                entryViewModel.dispatch(ClientEntryEvent.Ui.Open(target))
                when (choice) {
                    CoachAddChoice.CATALOG, CoachAddChoice.MANUAL -> Unit
                    CoachAddChoice.AI -> entryViewModel.dispatch(ClientEntryEvent.Ui.GenerateClicked)
                    CoachAddChoice.SAVED -> entryViewModel.dispatch(ClientEntryEvent.Ui.FavoritesClicked)
                }
            },
        )
    }
    entry.form?.let { ClientEntrySheet(it, entryViewModel::dispatch) }
}

private fun MealType.coachAddTitle(): Int = when (this) {
    MealType.BREAKFAST -> R.string.coach_add_title_breakfast
    MealType.LUNCH -> R.string.coach_add_title_lunch
    MealType.DINNER -> R.string.coach_add_title_dinner
    MealType.SNACK -> R.string.coach_add_title_snack
}
