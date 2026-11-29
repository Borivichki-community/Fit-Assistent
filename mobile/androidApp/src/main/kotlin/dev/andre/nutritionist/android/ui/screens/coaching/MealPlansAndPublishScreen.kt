package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.android.ui.components.ErrorContent
import dev.andre.nutritionist.android.ui.components.FitBottomNavigationBar
import dev.andre.nutritionist.android.ui.components.FitChoiceChip
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.screens.mealplans.PlanCommunitySection
import dev.andre.nutritionist.android.ui.screens.mealplans.PlanHeader
import dev.andre.nutritionist.android.ui.screens.mealplans.PlanMealSection
import dev.andre.nutritionist.android.ui.screens.mealplans.PlanSheets
import dev.andre.nutritionist.android.ui.screens.mealplans.PlanSummaryCard
import dev.andre.nutritionist.android.ui.screens.mealplans.PlanTabsRow
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.mealplans.MealPlansEvent
import dev.andre.nutritionist.presentation.mealplans.MealPlansUiState
import dev.andre.nutritionist.presentation.model.MealRecordUiModel

@Composable
fun MealPlansAndPublishScreen(
    state: MealPlansUiState,
    onEvent: (MealPlansEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onDestinationSelected: ((AppDestination) -> Unit)? = null,
    onOpenItem: (MealRecordUiModel) -> Unit = {},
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
                        onMenuClick = { onEvent(MealPlansEvent.Ui.MenuClicked) },
                    )
                    PlanTabsRow(
                        tabs = content.tabs,
                        onSelect = { onEvent(MealPlansEvent.Ui.PlanSelected(it)) },
                        onDelete = { onEvent(MealPlansEvent.Ui.DeleteClicked(it)) },
                        onNewClick = { onEvent(MealPlansEvent.Ui.NewPlanClicked) },
                    )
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
                        modifier = Modifier.weight(1f),
                    )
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
) {
    val plan = content.plan
    val hintSlot = plan?.sections?.firstOrNull { it.section.entries.isNotEmpty() }?.section?.type
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (plan == null) {
            item(key = "empty") { EmptyPlanCard(onCreate = { onEvent(MealPlansEvent.Ui.NewPlanClicked) }) }
        } else {
            item(key = "summary") {
                PlanSummaryCard(
                    summary = plan.summary,
                    onAddDishClick = {
                        plan.sections.firstOrNull()?.let { onEvent(MealPlansEvent.Ui.AddDishClicked(it.section.type)) }
                    },
                    onApplyDayClick = {
                        onEvent(MealPlansEvent.Ui.ApplyPlanDayClicked(plan.id, plan.selectedDay))
                    },
                    onSettingsClick = { onEvent(MealPlansEvent.Ui.SettingsClicked) },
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
        }
        item(key = "community") {
            PlanCommunitySection(query = state.searchQuery, plans = content.community, onEvent = onEvent)
        }
    }
}

@Composable
private fun EmptyPlanCard(onCreate: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Spacing.cardRadius),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel1),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.large),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.plans_empty_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.plans_empty_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onCreate, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.plans_create))
            }
        }
    }
}
