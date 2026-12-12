package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.background
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.android.ui.components.ErrorContent
import dev.andre.nutritionist.android.ui.components.FitBottomNavigationBar
import dev.andre.nutritionist.android.ui.components.FitChoiceChip
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.screens.mealplans.PlanSearchPanel
import dev.andre.nutritionist.android.ui.screens.mealplans.PlanHeader
import dev.andre.nutritionist.android.ui.screens.mealplans.PlanMealSection
import dev.andre.nutritionist.android.ui.screens.mealplans.PlanSheets
import dev.andre.nutritionist.android.ui.screens.mealplans.PlanSummaryCard
import dev.andre.nutritionist.android.ui.screens.mealplans.PlanTabsRow
import dev.andre.nutritionist.presentation.mealplans.MealPlansEvent
import dev.andre.nutritionist.presentation.mealplans.MealPlansUiState
import dev.andre.nutritionist.presentation.model.MealRecordUiModel
import androidx.compose.animation.AnimatedVisibility

@Composable
fun MealPlansAndPublishScreen(
    state: MealPlansUiState,
    onEvent: (MealPlansEvent.Ui) -> Unit,
    onBackClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onDestinationSelected: ((AppDestination) -> Unit)? = null,
    onOpenItem: (MealRecordUiModel) -> Unit = {},
    onOpenExercise: (dev.andre.nutritionist.domain.model.ExerciseCardId) -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (onDestinationSelected != null) {
                FitBottomNavigationBar(AppDestination.MealPlans(), onDestinationSelected)
            }
        },
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            when (val content = state.content) {
                MealPlansUiState.Content.Loading -> LoadingContent(modifier = Modifier.weight(1f))

                is MealPlansUiState.Content.Error -> ErrorContent(
                    message = content.message,
                    onRetry = { onEvent(MealPlansEvent.Ui.Retry) },
                    modifier = Modifier.weight(1f),
                )

                is MealPlansUiState.Content.Success -> {
                    PlanHeader(
                        header = content.header,
                        onBackClick = onBackClick,
                        onEditClick = { onEvent(MealPlansEvent.Ui.EditClicked) },
                        onSearchClick = { onEvent(MealPlansEvent.Ui.SearchToggled) },
                    )
                    AnimatedVisibility(visible = content.isSearchOpen, modifier = Modifier.weight(1f, fill = false)) {
                        PlanSearchPanel(query = state.searchQuery, plans = content.community, onEvent = onEvent)
                    }
                    if (!content.isSearchOpen) {
                        PlanTabsRow(
                            tabs = content.tabs,
                            onSelect = { onEvent(MealPlansEvent.Ui.PlanSelected(it)) },
                            onDelete = { onEvent(MealPlansEvent.Ui.DeleteClicked(it)) },
                            onNewClick = { onEvent(MealPlansEvent.Ui.NewPlanClicked) },
                        )
                        if (content.canAddShared) {
                            TextButton(
                                onClick = { onEvent(MealPlansEvent.Ui.AddSharedClicked) },
                                modifier = Modifier.padding(horizontal = Spacing.medium).testTag("add_shared_plan"),
                            ) {
                                Text(stringResource(R.string.plans_add_shared))
                            }
                        }
                        if (state.isSubmitting) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium),
                            )
                        }
                        MealPlanContent(
                            state = state,
                            content = content,
                            onEvent = onEvent,
                            onOpenItem = onOpenItem,
                            onOpenExercise = onOpenExercise,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
    state.sheet?.let { PlanSheets(sheet = it, isSubmitting = state.isSubmitting, onEvent = onEvent) }
}

@Composable
private fun MealPlanContent(
    state: MealPlansUiState,
    content: MealPlansUiState.Content.Success,
    onEvent: (MealPlansEvent.Ui) -> Unit,
    onOpenItem: (MealRecordUiModel) -> Unit,
    modifier: Modifier = Modifier,
    onOpenExercise: (dev.andre.nutritionist.domain.model.ExerciseCardId) -> Unit = {},
) {
    val plan = content.plan
    val hintSlot = plan?.sections?.firstOrNull { it.section.entries.isNotEmpty() }?.section?.type
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (plan == null) {
            item(key = "empty") { EmptyPlansMark() }
        } else {
            if (plan.isWorkout) item(key = "summary") {
                WorkoutPlanSummary(plan, onEvent)
            } else item(key = "summary") {
                PlanSummaryCard(
                    summary = plan.summary,
                    onAddDishClick = { onEvent(MealPlansEvent.Ui.GenerateDaysClicked) },
                    onActivateClick = { onEvent(MealPlansEvent.Ui.SetActiveClicked(plan.id)) },
                    onActionsClick = { onEvent(MealPlansEvent.Ui.MenuClicked) },
                )
            }
            if (plan.days.isNotEmpty()) {
                item(key = "days") {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        plan.days.forEach { day ->
                            FitChoiceChip(
                                label = day.label,
                                selected = day.isSelected,
                                onClick = { onEvent(MealPlansEvent.Ui.DaySelected(day.number)) },
                            )
                        }
                    }
                }
            }
            items(plan.sections, key = { "slot_${it.section.type.name}" }) { section ->
                PlanMealSection(
                    section = section,
                    canEdit = plan.canEdit,
                    showDeleteHint = section.section.type == hintSlot,
                    onEvent = onEvent,
                    onOpenItem = onOpenItem,
                )
            }
            if (plan.workout.isNotEmpty() || plan.canEdit) {
                item(key = "workout_title") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.plan_workout_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                            modifier = Modifier.weight(1f),
                        )
                        if (plan.canEdit) {
                            TextButton(
                                onClick = { onEvent(MealPlansEvent.Ui.AddExerciseClicked) },
                                modifier = Modifier.testTag("plan_add_exercise"),
                            ) { Text(stringResource(R.string.today_add_exercise)) }
                        }
                    }
                }
                items(plan.workout, key = { "workout_${it.id.raw}" }) { workout ->
                    dev.andre.nutritionist.android.ui.screens.exercises.ExerciseListCard(
                        item = dev.andre.nutritionist.presentation.exercises.ExerciseItemUi(
                            id = workout.exerciseId ?: dev.andre.nutritionist.domain.model.ExerciseCardId(workout.id.raw),
                            title = workout.title,
                            subtitle = workout.subtitle,
                            kindLabel = stringResource(R.string.plan_workout_tag),
                            badge = null,
                            likesLabel = null,
                            isFavorite = false,
                            hasPhoto = false,
                        ),
                        onClick = { workout.exerciseId?.let(onOpenExercise) },
                        onFavorite = null,
                    )
                    if (plan.canEdit) {
                        TextButton(onClick = { onEvent(MealPlansEvent.Ui.ItemRemoveClicked(workout.id)) }) {
                            Text(stringResource(R.string.activity_delete))
                        }
                    }
                }
            }
        }
    }
}

/** Некликабельный значок на фоне, пока планов нет; создаются они кнопкой в ряду вкладок. */
@Composable
private fun EmptyPlansMark() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp).testTag("plans_empty_mark"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = FitIcons.Meals,
            contentDescription = stringResource(R.string.plans_empty_title),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
            modifier = Modifier.size(96.dp),
        )
    }
}

/** Шапка плана упражнений: сводка тренировки дня и главные действия — без калорий и бюджета. */
@Composable
private fun WorkoutPlanSummary(
    plan: dev.andre.nutritionist.presentation.mealplans.SelectedPlanUiModel,
    onEvent: (MealPlansEvent.Ui) -> Unit,
) {
    val tokens = dev.andre.nutritionist.android.ui.theme.FitThemeTokens.colors
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, tokens.glassBorderLevel2),
        modifier = Modifier.fillMaxWidth().testTag("workout_plan_summary"),
    ) {
        Column(
            modifier = Modifier
                .background(
                    androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(tokens.activityAccent.copy(alpha = 0.22f), tokens.sunsetAccent.copy(alpha = 0.10f)),
                    ),
                )
                .padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(tokens.activityAccent.copy(alpha = 0.2f), androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) { androidx.compose.material3.Icon(FitIcons.Exercise, contentDescription = null, tint = tokens.activityAccent) }
                Column(modifier = Modifier.weight(1f).padding(horizontal = Spacing.small)) {
                    Text(plan.workoutTitle, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(plan.workoutSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (plan.canEdit) {
                    androidx.compose.material3.IconButton(onClick = { onEvent(MealPlansEvent.Ui.MenuClicked) }) {
                        androidx.compose.material3.Icon(FitIcons.MoreVertical, contentDescription = null)
                    }
                }
            }
            if (plan.canEdit) {
                androidx.compose.material3.Button(
                    onClick = { onEvent(MealPlansEvent.Ui.AddExerciseClicked) },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = tokens.activityAccent, contentColor = androidx.compose.ui.graphics.Color.Black),
                    modifier = Modifier.fillMaxWidth().testTag("workout_plan_add"),
                ) {
                    androidx.compose.material3.Icon(FitIcons.Plus, contentDescription = null)
                    Text(stringResource(R.string.today_add_exercise), fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}
