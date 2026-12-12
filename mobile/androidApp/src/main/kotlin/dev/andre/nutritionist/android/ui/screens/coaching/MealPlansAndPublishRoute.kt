package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.mealplans.MealPlansEvent
import dev.andre.nutritionist.presentation.mealplans.MealPlansNews
import dev.andre.nutritionist.presentation.mealplans.MealPlansViewModel
import org.koin.androidx.compose.koinViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import dev.andre.nutritionist.presentation.addmeal.NewCardKind
import dev.andre.nutritionist.presentation.catalog.CatalogTab

@Composable
fun MealPlansAndPublishRoute(
    userId: UserId,
    isCoach: Boolean,
    initialPlanId: MealPlanTemplateId?,
    onBackClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onDestinationSelected: ((AppDestination) -> Unit)? = null,
    onOpenRecipe: (RecipeId) -> Unit = {},
    onOpenProduct: (ProductId) -> Unit = {},
    /** Вид показанных планов; null — без переключателя (план открыт по ссылке). */
    planKind: dev.andre.nutritionist.domain.model.PlanKind? = null,
    viewModel: MealPlansViewModel = koinViewModel(),
    clientPlansOnly: Boolean = false,
    clientId: UserId? = null,
    onAddFromCatalog: (MealPlanPlacement, CatalogTab) -> Unit = { _, _ -> },
    onAddWithAi: (MealPlanPlacement, Int) -> Unit = { _, _ -> },
    onCreateCard: (MealPlanPlacement, NewCardKind) -> Unit = { _, _ -> },
    onGenerateDays: (MealPlansNews.NavigateToPlanGenerator) -> Unit = {},
    onOpenExercise: (dev.andre.nutritionist.domain.model.ExerciseCardId) -> Unit = {},
    onAddExercises: (MealPlanPlacement) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(userId, isCoach, initialPlanId, clientPlansOnly, clientId) {
        viewModel.dispatch(
            MealPlansEvent.Ui.Load(
                userId = userId,
                isCoach = isCoach,
                initialPlanId = initialPlanId,
                clientPlansOnly = clientPlansOnly,
                clientId = clientId,
            ),
        )
    }

    LaunchedEffect(planKind) { planKind?.let { viewModel.dispatch(MealPlansEvent.Ui.KindSelected(it)) } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.dispatch(MealPlansEvent.Ui.Refresh)
    }

    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is MealPlansNews.ShowSnackbar -> snackbarHostState.showSnackbar(news.message)
                is MealPlansNews.NavigateToCatalog -> onAddFromCatalog(news.placement, news.tab)
                is MealPlansNews.NavigateToExercises -> onAddExercises(news.placement)
                is MealPlansNews.NavigateToAiGenerator -> onAddWithAi(news.placement, news.targetCalories)
                is MealPlansNews.NavigateToCreate -> onCreateCard(news.placement, news.kind)
                is MealPlansNews.NavigateToPlanGenerator -> onGenerateDays(news)
                is MealPlansNews.ShowUndoRemove -> {
                    val result = snackbarHostState.showSnackbar(
                        message = news.message,
                        actionLabel = news.actionLabel,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.dispatch(MealPlansEvent.Ui.UndoRemoveClicked)
                    }
                }
            }
        }
    }

    MealPlansAndPublishScreen(
        state = state,
        onEvent = viewModel::dispatch,
        onBackClick = onBackClick,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
        onDestinationSelected = onDestinationSelected,
        onOpenExercise = onOpenExercise,
        onOpenItem = { entry ->
            val sourceId = entry.sourceId?.takeIf { it.isNotBlank() }
            if (sourceId != null) {
                when (entry.sourceType) {
                    EntrySourceType.RECIPE -> onOpenRecipe(RecipeId(sourceId))
                    EntrySourceType.PRODUCT -> onOpenProduct(ProductId(sourceId))
                    EntrySourceType.CUSTOM, EntrySourceType.UNSPECIFIED -> Unit
                }
            }
        },
    )
}
