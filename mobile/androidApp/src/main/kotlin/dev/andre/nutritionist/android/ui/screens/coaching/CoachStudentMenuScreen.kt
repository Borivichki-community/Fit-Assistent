package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import dev.andre.nutritionist.android.ui.components.CircleIconButton
import dev.andre.nutritionist.android.ui.components.FitIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.ErrorContent
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.domain.model.GrantSource
import dev.andre.nutritionist.presentation.coaching.CoachStudentMenuEvent
import dev.andre.nutritionist.presentation.coaching.CoachStudentMenuUiState

@Composable
fun CoachStudentMenuScreen(
    state: CoachStudentMenuUiState,
    onEvent: (CoachStudentMenuEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    studentLabel: String? = null,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                CircleIconButton(FitIcons.ChevronLeft, stringResource(R.string.common_back), onBackClick)
                Text(
                    stringResource(R.string.coach_diary_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                CircleIconButton(
                    icon = FitIcons.Meals,
                    contentDescription = stringResource(R.string.coaching_workspace_plans_tab),
                    onClick = { onEvent(CoachStudentMenuEvent.Ui.OpenMealPlansClicked) },
                )
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = coachCardColor),
                shape = RoundedCornerShape(22.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(Spacing.medium),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(shape = CircleShape, color = coachAccent.copy(alpha = 0.13f)) {
                        Icon(FitIcons.Profile, null, Modifier.padding(Spacing.small), tint = coachAccent)
                    }
                    Column {
                        Text(studentLabel ?: state.studentIdLabel, style = MaterialTheme.typography.titleMedium)
                        Text(state.dateLabel, color = coachAccent, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(
                    FitIcons.ChevronLeft,
                    stringResource(R.string.coach_calendar_previous),
                    onClick = { onEvent(CoachStudentMenuEvent.Ui.PreviousDayClicked) },
                )
                Text(state.monthLabel, style = MaterialTheme.typography.titleSmall)
                CircleIconButton(
                    FitIcons.ChevronRight,
                    stringResource(R.string.coach_calendar_next),
                    onClick = { onEvent(CoachStudentMenuEvent.Ui.NextDayClicked) },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                state.weekDays.forEach { day ->
                    Surface(
                        onClick = { onEvent(CoachStudentMenuEvent.Ui.DateSelected(day.dateEpochMs)) },
                        color = if (day.isSelected) coachAccent else coachCardColor,
                        contentColor = if (day.isSelected) Color(0xFF00391E) else MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(day.dayOfWeekName, style = MaterialTheme.typography.labelSmall)
                            Text(day.dayOfMonth, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }

            when (val content = state.content) {
                CoachStudentMenuUiState.Content.Loading -> {
                    LoadingContent(modifier = Modifier.weight(1f))
                }

                is CoachStudentMenuUiState.Content.Error -> {
                    ErrorContent(
                        message = content.message,
                        onRetry = { onEvent(CoachStudentMenuEvent.Ui.Retry) },
                        modifier = Modifier.weight(1f),
                    )
                }

                is CoachStudentMenuUiState.Content.Success -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.small),
                    ) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = coachCardColor,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(Spacing.medium),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Surface(shape = CircleShape, color = coachAccent.copy(alpha = 0.12f)) {
                                            Text(
                                                text = content.selectedPlanTitle ?: stringResource(R.string.coach_diary_no_plan),
                                                color = coachAccent,
                                                style = MaterialTheme.typography.labelMedium,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            )
                                        }
                                        TextButton(
                                            onClick = { onEvent(CoachStudentMenuEvent.Ui.OpenMealPlansClicked) },
                                        ) {
                                            Text(stringResource(R.string.coach_diary_assign))
                                        }
                                    }
                                    val nutrition = content.nutrition
                                    if (nutrition == null) {
                                        Text(
                                            text = content.factSummaryLabel,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = coachAccent,
                                        )
                                    } else {
                                        CoachClientNutrition(nutrition)
                                    }
                                    content.diaryError?.takeIf { it.isNotBlank() }?.let { errorMessage ->
                                        Text(
                                            text = errorMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Text(
                                stringResource(R.string.coach_diary_meals),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            if (content.diaryEntries.isEmpty() && content.diaryError == null) {
                                Text(stringResource(R.string.coach_diary_no_food))
                            }
                        }

                        items(content.sections, key = { it.label }) { section ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = coachCardColor),
                                shape = RoundedCornerShape(22.dp),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(Spacing.medium),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.small),
                                ) {
                                    Text(section.label, color = coachAccent, style = MaterialTheme.typography.titleMedium)
                                    section.entries.forEach { entry ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Column(Modifier.fillMaxWidth().padding(Spacing.small)) {
                                                Text(entry.title, fontWeight = FontWeight.SemiBold)
                                                Text(entry.nutritionLabel, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = coachCardColor,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(Spacing.medium),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.coach_menu_assign_section),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    OutlinedTextField(
                                        value = state.planIdInput,
                                        onValueChange = { onEvent(CoachStudentMenuEvent.Ui.PlanIdChanged(it)) },
                                        label = { Text(stringResource(R.string.student_coaching_plan_id_placeholder)) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    OutlinedTextField(
                                        value = state.expiresDaysInput,
                                        onValueChange = { onEvent(CoachStudentMenuEvent.Ui.ExpiresDaysChanged(it)) },
                                        label = { Text(stringResource(R.string.coach_menu_expires_placeholder)) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(
                                            GrantSource.COACH_GRANT,
                                            GrantSource.SUBSCRIPTION,
                                            GrantSource.PURCHASE,
                                        ).forEach { source ->
                                            val selected = state.selectedGrantSource == source
                                            if (selected) {
                                                Button(
                                                    onClick = {
                                                        onEvent(CoachStudentMenuEvent.Ui.GrantSourceSelected(source))
                                                    },
                                                ) {
                                                    Text(source.name, style = MaterialTheme.typography.labelSmall)
                                                }
                                            } else {
                                                OutlinedButton(
                                                    onClick = {
                                                        onEvent(CoachStudentMenuEvent.Ui.GrantSourceSelected(source))
                                                    },
                                                ) {
                                                    Text(source.name, style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    }
                                    Button(
                                        onClick = { onEvent(CoachStudentMenuEvent.Ui.GrantAccessClicked) },
                                        enabled = !state.isSubmittingGrant,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(stringResource(R.string.coach_menu_grant_btn))
                                    }
                                }
                            }
                        }

                        items(content.availablePlans, key = { it.id.raw }) { option ->
                            OutlinedButton(
                                onClick = { onEvent(CoachStudentMenuEvent.Ui.PlanSelected(option.id)) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("${option.title} (${option.subtitle})")
                            }
                        }

                        items(content.issuedGrants, key = { it.grantId.raw }) { grant ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(Spacing.small),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = grant.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = {
                                            onEvent(CoachStudentMenuEvent.Ui.RevokeAccessClicked(grant.grantId))
                                        },
                                    ) {
                                        Text(stringResource(R.string.coach_menu_revoke_btn))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
