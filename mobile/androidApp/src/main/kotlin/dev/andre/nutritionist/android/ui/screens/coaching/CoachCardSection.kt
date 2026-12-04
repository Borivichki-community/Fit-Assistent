package dev.andre.nutritionist.android.ui.screens.coaching

import dev.andre.nutritionist.domain.model.CoachWork
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitSwitchRow
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.coachcard.CoachCardEvent
import dev.andre.nutritionist.presentation.coachcard.CoachCardNews
import dev.andre.nutritionist.presentation.coachcard.CoachCardUiState
import dev.andre.nutritionist.presentation.coachcard.CoachCardViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
fun CoachCardRoute(
    userId: UserId,
    viewModel: CoachCardViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(userId) {
        viewModel.dispatch(CoachCardEvent.Ui.Load(userId))
    }
    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is CoachCardNews.ShowMessage -> snackbarHostState.showSnackbar(news.message)
            }
        }
    }

    Column {
        CoachCardSection(state, viewModel::dispatch)
        SnackbarHost(snackbarHostState)
    }
}

/** Анкета для списка тренеров. */
@Composable
fun CoachCardSection(state: CoachCardUiState, onEvent: (CoachCardEvent.Ui) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            Text(stringResource(R.string.coach_card_title), style = MaterialTheme.typography.titleMedium)
            state.notice?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (state.canRetry) {
                TextButton(onClick = { onEvent(CoachCardEvent.Ui.Retry) }) {
                    Text(stringResource(R.string.coach_directory_retry))
                }
            }
            FitSwitchRow(
                title = stringResource(R.string.coach_card_listed),
                checked = state.offersCoaching,
                onCheckedChange = { onEvent(CoachCardEvent.Ui.ListedChanged(it)) },
                enabled = state.isEditable,
                modifier = Modifier.testTag("coach_card_listed"),
            )
            OutlinedTextField(
                value = state.about,
                onValueChange = { onEvent(CoachCardEvent.Ui.AboutChanged(it)) },
                enabled = state.isEditable,
                label = { Text(stringResource(R.string.coach_offer_about)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("coach_card_about"),
            )
            fun change(next: CoachWork) = onEvent(CoachCardEvent.Ui.WorkChanged(next))
            OutlinedTextField(
                value = state.work.city,
                onValueChange = { change(state.work.copy(city = it)) },
                enabled = state.isEditable,
                label = { Text(stringResource(R.string.coach_work_city)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("coach_card_city"),
            )
            OutlinedTextField(
                value = state.work.gym,
                onValueChange = { change(state.work.copy(gym = it)) },
                enabled = state.isEditable,
                label = { Text(stringResource(R.string.coach_work_gym)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("coach_card_gym"),
            )
            FitSwitchRow(
                title = stringResource(R.string.coach_card_plans_only),
                checked = state.work.plansOnly,
                onCheckedChange = { change(state.work.copy(plansOnly = it)) },
                enabled = state.isEditable,
                modifier = Modifier.testTag("coach_card_plans"),
            )
            FitSwitchRow(
                title = stringResource(R.string.coach_card_home_visits),
                checked = state.work.homeVisits,
                onCheckedChange = { change(state.work.copy(homeVisits = it)) },
                enabled = state.isEditable,
                modifier = Modifier.testTag("coach_card_home"),
            )
            FitSwitchRow(
                title = stringResource(R.string.coach_card_private),
                checked = state.work.privateTrainer,
                onCheckedChange = { change(state.work.copy(privateTrainer = it)) },
                enabled = state.isEditable,
                modifier = Modifier.testTag("coach_card_private"),
            )
            Button(
                onClick = { onEvent(CoachCardEvent.Ui.SaveClicked) },
                enabled = state.canSave,
                modifier = Modifier.fillMaxWidth().testTag("coach_card_save"),
            ) {
                Text(stringResource(R.string.coach_card_save))
            }
        }
    }
}
