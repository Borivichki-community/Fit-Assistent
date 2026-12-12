package dev.andre.nutritionist.android.ui.screens.coaching

import dev.andre.nutritionist.domain.model.CoachWork
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.domain.model.CoachCover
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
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
            CoachCoverPicker(state, onEvent)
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

/** Отдельная страница анкеты тренера: открывается из профиля кнопкой рядом с «Поделиться профилем». */
@Composable
fun CoachSurveyScreen(userId: UserId, onBackClick: () -> Unit) {
    androidx.compose.material3.Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            dev.andre.nutritionist.android.ui.components.FitScreenHeader(
                title = stringResource(R.string.profile_coach_survey_title),
                onBackClick = onBackClick,
            )
            Column(modifier = Modifier.padding(horizontal = Spacing.medium).testTag("coach_survey_page")) {
                CoachCardRoute(userId)
            }
        }
    }
}

/** Фон шапки: превью, готовые градиенты и своя картинка. Выбор применяется сразу и сохраняется на телефоне. */
@Composable
private fun CoachCoverPicker(state: CoachCardUiState, onEvent: (CoachCardEvent.Ui) -> Unit) {
    val tokens = dev.andre.nutritionist.android.ui.theme.FitThemeTokens.colors
    val gallery = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri -> uri?.let { onEvent(CoachCardEvent.Ui.CoverPictureChosen(it.toString())) } }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small), modifier = Modifier.testTag("coach_cover_picker")) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp)
                .clip(RoundedCornerShape(20.dp)),
        ) {
            CoachCoverBackground(state.cover, Modifier.matchParentSize())
            Text(
                stringResource(R.string.coach_cover_preview),
                style = MaterialTheme.typography.labelLarge,
                color = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.BottomStart)
                    .padding(12.dp)
                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Text(stringResource(R.string.coach_cover_title), style = MaterialTheme.typography.labelLarge)
        val tiles = state.coverOptions.chunked(COVER_COLUMNS)
        tiles.forEachIndexed { row, options ->
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                options.forEach { option ->
                    val name = coverName(option.gradient)
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(coverBrush(option.gradient))
                            .border(
                                width = if (option.isSelected) 3.dp else 0.dp,
                                color = if (option.isSelected) tokens.emeraldAccent else androidx.compose.ui.graphics.Color.Transparent,
                                shape = RoundedCornerShape(16.dp),
                            )
                            .selectable(
                                selected = option.isSelected,
                                enabled = state.isCoverEditable,
                                role = androidx.compose.ui.semantics.Role.RadioButton,
                                onClick = { onEvent(CoachCardEvent.Ui.CoverPicked(CoachCover.Gradient(option.gradient))) },
                            )
                            .semantics { contentDescription = name }
                            .testTag("coach_cover_option_${option.gradient.key}"),
                    )
                }
                if (row == tiles.lastIndex) {
                    androidx.compose.foundation.layout.Box(
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(
                                width = if (state.isPictureSelected) 3.dp else 1.dp,
                                color = if (state.isPictureSelected) tokens.emeraldAccent else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(16.dp),
                            )
                            .clickable(
                                enabled = state.isCoverEditable,
                                onClickLabel = stringResource(R.string.coach_cover_picture),
                            ) {
                                gallery.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                                    ),
                                )
                            }
                            .testTag("coach_cover_option_picture"),
                    ) {
                        androidx.compose.material3.Icon(
                            dev.andre.nutritionist.android.ui.components.FitIcons.Camera,
                            contentDescription = stringResource(R.string.coach_cover_picture),
                            tint = tokens.emeraldAccent,
                        )
                    }
                }
            }
        }
        state.coverNote?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private const val COVER_COLUMNS = 3
