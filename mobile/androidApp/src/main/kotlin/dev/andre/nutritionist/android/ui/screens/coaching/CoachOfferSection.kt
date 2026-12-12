package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import dev.andre.nutritionist.android.ui.components.FitIcons
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitSwitchRow
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.coachoffer.CoachOfferEvent
import dev.andre.nutritionist.presentation.coachoffer.CoachOfferNews
import dev.andre.nutritionist.presentation.coachoffer.CoachOfferUi
import dev.andre.nutritionist.presentation.coachoffer.CoachOfferViewModel
import org.koin.androidx.compose.koinViewModel

/** «О себе», цены и заявка на странице тренера; у остальных авторов ничего не показывается. */
@Composable
fun CoachOfferRoute(
    coachId: UserId,
    userId: UserId?,
    snackbarHostState: SnackbarHostState,
    viewModel: CoachOfferViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(coachId) {
        viewModel.dispatch(CoachOfferEvent.Ui.Load(coachId, userId))
    }
    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is CoachOfferNews.ShowMessage -> snackbarHostState.showSnackbar(news.message)
            }
        }
    }

    state.offer?.let { offer ->
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.medium)) {
            CoachOfferSection(offer, viewModel::dispatch)
            dev.andre.nutritionist.android.ui.screens.payments.CoachPaymentsSection(coachId, offer, snackbarHostState)
        }
    }
}

@Composable
fun CoachOfferSection(offer: CoachOfferUi, onEvent: (CoachOfferEvent.Ui) -> Unit) {
    val tokens = FitThemeTokens.colors
    val titleStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
    Column(
        modifier = Modifier.fillMaxWidth().testTag("coach_offer"),
        verticalArrangement = Arrangement.spacedBy(Spacing.medium),
    ) {
        offer.locationLabel?.let { location ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                androidx.compose.material3.Icon(FitIcons.Flag, contentDescription = null, tint = tokens.emeraldAccent, modifier = Modifier.size(16.dp))
                Text(location, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Главное действие — крупно, сразу под шапкой; рядом статус, если связь уже есть.
        offer.statusLabel?.let {
            Surface(shape = RoundedCornerShape(50), color = tokens.emeraldAccent.copy(alpha = 0.14f)) {
                Text(
                    it,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.emeraldAccent,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        if (offer.showRequest) {
            var isConfirming by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
            Button(
                onClick = { isConfirming = true },
                enabled = offer.isSendEnabled,
                shape = RoundedCornerShape(16.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = tokens.emeraldAccent, contentColor = androidx.compose.ui.graphics.Color.Black),
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("coach_offer_request"),
            ) {
                androidx.compose.material3.Icon(FitIcons.Coach, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(stringResource(R.string.coach_offer_request), fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
            }
            FitSwitchRow(
                title = stringResource(R.string.coach_offer_open_diary),
                checked = offer.canViewDiary,
                onCheckedChange = { onEvent(CoachOfferEvent.Ui.DiaryAccessChanged(it)) },
            )
                // Перед отправкой — что именно увидит тренер.
                if (isConfirming) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { isConfirming = false },
                        title = { Text(stringResource(R.string.coach_offer_confirm_title)) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                                Text(stringResource(R.string.coach_offer_confirm_profile))
                                Text(
                                    stringResource(
                                        if (offer.canViewDiary) R.string.coach_offer_confirm_diary_on else R.string.coach_offer_confirm_diary_off,
                                    ),
                                )
                                Text(
                                    stringResource(R.string.coach_offer_confirm_later),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    isConfirming = false
                                    onEvent(CoachOfferEvent.Ui.RequestClicked)
                                },
                                modifier = Modifier.testTag("coach_offer_confirm"),
                            ) { Text(stringResource(R.string.coach_offer_confirm_send)) }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { isConfirming = false }) {
                                Text(stringResource(R.string.coach_feedback_cancel))
                            }
                        },
                    )
                }
        }
        OfferCard {
            Text(stringResource(R.string.coach_offer_about), style = titleStyle)
            Text(offer.about, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OfferCard {
            Text(stringResource(R.string.coach_offer_formats), style = titleStyle)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small), modifier = Modifier.fillMaxWidth()) {
                offer.formats.forEach { format -> FormatTile(format, Modifier.weight(1f)) }
            }
        }
        if (offer.plans.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.coach_offer_plans), style = titleStyle, modifier = Modifier.weight(1f))
                Text(offer.plansCountLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            offer.plans.forEach { plan -> PlanOfferCard(plan) }
        }
    }
}

@Composable
private fun OfferCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Spacing.cardRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel1),
    ) {
        Column(modifier = Modifier.padding(Spacing.medium), verticalArrangement = Arrangement.spacedBy(Spacing.small), content = content)
    }
}

@Composable
private fun FormatTile(format: dev.andre.nutritionist.presentation.coachoffer.CoachFormatUi, modifier: Modifier) {
    val tokens = FitThemeTokens.colors
    val color = if (format.isOn) tokens.emeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (format.isOn) tokens.emeraldAccent.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(vertical = 12.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.material3.Icon(
                imageVector = when (format.kind) {
                    dev.andre.nutritionist.presentation.coachoffer.CoachFormatKind.ONLINE -> FitIcons.Mail
                    dev.andre.nutritionist.presentation.coachoffer.CoachFormatKind.GYM -> FitIcons.Exercise
                    dev.andre.nutritionist.presentation.coachoffer.CoachFormatKind.HOME -> FitIcons.Profile
                },
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(22.dp),
            )
            Text(format.label, style = MaterialTheme.typography.labelMedium, color = if (format.isOn) MaterialTheme.colorScheme.onSurface else color)
        }
    }
}

@Composable
private fun PlanOfferCard(plan: dev.andre.nutritionist.presentation.coachoffer.CoachPlanOfferUi) {
    val tokens = FitThemeTokens.colors
    val accent = if (plan.isWorkout) tokens.activityAccent else tokens.emeraldAccent
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, tokens.glassBorderLevel1),
        modifier = Modifier.fillMaxWidth().testTag("coach_offer_plan_${plan.key}"),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.size(44.dp).background(accent.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    if (plan.isWorkout) FitIcons.Exercise else FitIcons.Bowl,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(plan.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                Text(plan.detailLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(plan.price, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = tokens.emeraldAccent)
        }
    }
}
