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

    state.offer?.let { CoachOfferSection(it, viewModel::dispatch) }
}

@Composable
fun CoachOfferSection(offer: CoachOfferUi, onEvent: (CoachOfferEvent.Ui) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("coach_offer"),
        shape = RoundedCornerShape(Spacing.cardRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            val titleStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.coach_offer_about), style = titleStyle)
            offer.workLabel?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
            Text(offer.about, style = MaterialTheme.typography.bodyMedium)
            if (offer.plans.isNotEmpty()) {
                Text(stringResource(R.string.coach_offer_plans), style = titleStyle)
                offer.plans.forEach { plan ->
                    Column {
                        Text(plan.title, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            plan.priceLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = FitThemeTokens.colors.emeraldAccent,
                        )
                    }
                }
            }
            offer.statusLabel?.let {
                Text(it, style = MaterialTheme.typography.labelLarge, color = FitThemeTokens.colors.emeraldAccent)
            }
            if (offer.showRequest) {
                FitSwitchRow(
                    title = stringResource(R.string.coach_offer_open_diary),
                    checked = offer.canViewDiary,
                    onCheckedChange = { onEvent(CoachOfferEvent.Ui.DiaryAccessChanged(it)) },
                )
                Button(
                    onClick = { onEvent(CoachOfferEvent.Ui.RequestClicked) },
                    enabled = offer.isSendEnabled,
                    modifier = Modifier.fillMaxWidth().testTag("coach_offer_request"),
                ) {
                    Text(stringResource(R.string.coach_offer_request))
                }
            }
        }
    }
}
