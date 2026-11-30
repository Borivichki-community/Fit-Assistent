package dev.andre.nutritionist.android.ui.screens.coaching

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
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitChoiceChip
import dev.andre.nutritionist.android.ui.components.FitScreenHeader
import dev.andre.nutritionist.android.ui.components.FitSection
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.assignedplans.AcceptedPlanUi
import dev.andre.nutritionist.presentation.assignedplans.AssignedPlansEvent
import dev.andre.nutritionist.presentation.assignedplans.AssignedPlansUiState
import dev.andre.nutritionist.presentation.assignedplans.EntitlementUi
import dev.andre.nutritionist.presentation.assignedplans.PlanProposalUi

/** Планы тренера у клиента: ответ на предложения, перенос дней в дневник и права доступа. */
@Composable
fun AssignedPlansScreen(
    state: AssignedPlansUiState,
    onEvent: (AssignedPlansEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    onBrowseMenus: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            FitScreenHeader(title = stringResource(R.string.assigned_title), onBackClick = onBackClick)
            if (state.isRefreshing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = FitThemeTokens.colors.emeraldAccent,
                )
            }
            when (val content = state.content) {
                AssignedPlansUiState.Content.Loading -> LoadingContent(modifier = Modifier.weight(1f))

                is AssignedPlansUiState.Content.Success -> LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().testTag("assigned_plans_list"),
                    contentPadding = PaddingValues(Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(Spacing.medium),
                ) {
                    val banner = state.banner
                    if (banner != null) {
                        item {
                            Column {
                                Note(banner)
                                TextButton(onClick = { onEvent(AssignedPlansEvent.Ui.Refresh) }) {
                                    Text(stringResource(R.string.assigned_refresh))
                                }
                            }
                        }
                    }
                    if (content.isEmpty) {
                        item { Note(stringResource(R.string.assigned_empty)) }
                    }
                    items(content.proposals, key = { it.id.raw }) { ProposalCard(it, onEvent) }
                    items(content.accepted, key = { it.id.raw }) { AcceptedCard(it, onEvent) }
                    if (content.entitlements.isNotEmpty()) {
                        item { EntitlementsCard(content.entitlements) }
                    }
                    item {
                        OutlinedButton(onClick = onBrowseMenus, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.assigned_browse))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProposalCard(
    proposal: PlanProposalUi,
    onEvent: (AssignedPlansEvent.Ui) -> Unit,
) {
    var isPickingDate by remember(proposal.id) { mutableStateOf(false) }
    var isExpanded by rememberSaveable(proposal.id.raw) { mutableStateOf(false) }
    FitSection(title = stringResource(R.string.assigned_proposals)) {
        PlanTitle(proposal.title, "${proposal.coachLabel} · ${proposal.summaryLabel}")
        if (proposal.note.isNotBlank()) Line(proposal.note)
        if (isExpanded) {
            proposal.days.forEach { day ->
                PlanTitle(day.title, "")
                day.dishes.forEach { Line(it) }
            }
        } else {
            proposal.dishes.take(PREVIEW_DISHES).forEach { Line(it) }
            if (proposal.dishes.size > PREVIEW_DISHES) {
                Line(stringResource(R.string.assigned_more_dishes, proposal.dishes.size - PREVIEW_DISHES))
            }
        }
        TextButton(
            onClick = { isExpanded = !isExpanded },
            modifier = Modifier.padding(horizontal = Spacing.extraSmall).testTag("proposal_expand"),
        ) {
            Text(stringResource(if (isExpanded) R.string.assigned_collapse else R.string.assigned_expand))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = proposal.startDateLabel,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.weight(1f).padding(top = Spacing.small),
            )
            TextButton(onClick = { isPickingDate = true }) {
                Text(stringResource(R.string.assigned_pick_date))
            }
        }
        proposal.datesLabel?.let { Line(it) }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium, vertical = Spacing.small),
            horizontalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            Button(
                onClick = { onEvent(AssignedPlansEvent.Ui.AcceptClicked(proposal.id)) },
                enabled = !proposal.isBusy,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.assigned_accept))
            }
            OutlinedButton(
                onClick = { onEvent(AssignedPlansEvent.Ui.DeclineClicked(proposal.id)) },
                enabled = !proposal.isBusy,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.student_coaching_decline))
            }
        }
    }
    if (isPickingDate) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = proposal.startDateUtcMillis)
        DatePickerDialog(
            onDismissRequest = { isPickingDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            onEvent(AssignedPlansEvent.Ui.StartDatePicked(proposal.id, it))
                        }
                        isPickingDate = false
                    },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { isPickingDate = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun AcceptedCard(
    plan: AcceptedPlanUi,
    onEvent: (AssignedPlansEvent.Ui) -> Unit,
) {
    FitSection(title = stringResource(R.string.assigned_accepted)) {
        PlanTitle(plan.title, "${plan.coachLabel} · ${plan.summaryLabel}")
        Line(plan.accessLabel)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Spacing.medium, vertical = Spacing.small),
            horizontalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            plan.days.forEach { day ->
                FitChoiceChip(
                    label = if (day.isApplied) "✓ ${day.label}" else day.label,
                    selected = day.isSelected,
                    onClick = { onEvent(AssignedPlansEvent.Ui.DaySelected(plan.id, day.number)) },
                )
            }
        }
        plan.dishes.forEach { Line(it) }
        Button(
            onClick = { onEvent(AssignedPlansEvent.Ui.ApplyClicked(plan.id)) },
            enabled = plan.canApply,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium, vertical = Spacing.small),
        ) {
            Text(plan.applyLabel)
        }
    }
}

@Composable
private fun EntitlementsCard(entitlements: List<EntitlementUi>) {
    FitSection(title = stringResource(R.string.assigned_access)) {
        entitlements.forEach { entitlement ->
            PlanTitle(entitlement.title, "${entitlement.sourceLabel} · ${entitlement.termLabel}")
        }
    }
}

@Composable
private fun PlanTitle(
    title: String,
    subtitle: String,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium, vertical = Spacing.small)) {
        Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        if (subtitle.isNotEmpty()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Line(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = Spacing.medium, vertical = Spacing.extraSmall / 2),
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private const val PREVIEW_DISHES = 4
