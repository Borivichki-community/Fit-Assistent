package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import dev.andre.nutritionist.domain.model.CoachWork
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.FitScreenHeader
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.components.RemotePhoto
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.coachdirectory.CoachDirectoryEvent
import dev.andre.nutritionist.presentation.coachdirectory.CoachDirectoryUiState
import dev.andre.nutritionist.presentation.coachdirectory.CoachDirectoryViewModel
import dev.andre.nutritionist.presentation.coachdirectory.CoachListItemUi
import org.koin.androidx.compose.koinViewModel

@Composable
fun CoachDirectoryRoute(
    onBackClick: () -> Unit,
    onOpenCoach: (UserId) -> Unit,
    viewModel: CoachDirectoryViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        // Возврат из профиля тренера не перечитывает уже пролистанный список.
        if (viewModel.state.value.coaches.isEmpty()) viewModel.dispatch(CoachDirectoryEvent.Ui.Load)
    }
    CoachDirectoryScreen(state, viewModel::dispatch, onBackClick, onOpenCoach)
}

/** Все тренеры по имени; нажатие открывает профиль. */
@Composable
fun CoachDirectoryScreen(
    state: CoachDirectoryUiState,
    onEvent: (CoachDirectoryEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    onOpenCoach: (UserId) -> Unit,
) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Поиск — сама строка имени ниже; отдельной кнопки поиска в шапке нет.
            FitScreenHeader(title = stringResource(R.string.coach_directory_title), onBackClick = onBackClick)
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("coach_directory"),
                contentPadding = PaddingValues(Spacing.medium),
                verticalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                item {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = { onEvent(CoachDirectoryEvent.Ui.QueryChanged(it)) },
                        placeholder = { Text(stringResource(R.string.coach_search_name)) },
                        leadingIcon = { androidx.compose.material3.Icon(FitIcons.Search, contentDescription = null) },
                        trailingIcon = {
                            // Фильтры по городу, залу и формату сворачиваются, чтобы не заслонять список.
                            androidx.compose.material3.FilledTonalIconToggleButton(
                                checked = state.isSearchOpen,
                                onCheckedChange = { onEvent(CoachDirectoryEvent.Ui.SearchToggled) },
                                colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconToggleButtonColors(
                                    checkedContainerColor = FitThemeTokens.colors.emeraldAccent.copy(alpha = 0.16f),
                                    checkedContentColor = FitThemeTokens.colors.emeraldAccent,
                                ),
                                modifier = Modifier.padding(end = 4.dp).testTag("coach_filters_toggle"),
                            ) {
                                Icon(FitIcons.Sliders, contentDescription = stringResource(R.string.coach_filters_toggle))
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth().testTag("coach_search_name"),
                    )
                }
                if (state.isSearchOpen) {
                    item { CoachSearchPanel(state.draft, onEvent) }
                }
                state.filterLabel?.let { label ->
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = { onEvent(CoachDirectoryEvent.Ui.SearchCleared) },
                                modifier = Modifier.testTag("coach_search_reset"),
                            ) { Text(stringResource(R.string.coach_search_reset)) }
                        }
                    }
                }
                items(state.coaches, key = { it.id.raw }) { coach -> CoachItem(coach) { onOpenCoach(coach.id) } }
                state.message?.let { message ->
                    item { Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (state.canRetry || state.canLoadMore) {
                    item {
                        OutlinedButton(
                            onClick = { onEvent(CoachDirectoryEvent.Ui.LoadMore) },
                            modifier = Modifier.fillMaxWidth().testTag("coach_directory_more"),
                        ) {
                            Text(
                                stringResource(
                                    if (state.canRetry) R.string.coach_directory_retry else R.string.coach_directory_more,
                                ),
                            )
                        }
                    }
                }
                if (state.isLoading) {
                    item { LoadingContent(Modifier.fillMaxWidth().height(96.dp)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoachSearchPanel(draft: CoachWork, onEvent: (CoachDirectoryEvent.Ui) -> Unit) {
    fun change(next: CoachWork) = onEvent(CoachDirectoryEvent.Ui.DraftChanged(next))
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        OutlinedTextField(
            value = draft.city,
            onValueChange = { change(draft.copy(city = it)) },
            label = { Text(stringResource(R.string.coach_work_city)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("coach_search_city"),
        )
        OutlinedTextField(
            value = draft.gym,
            onValueChange = { change(draft.copy(gym = it)) },
            label = { Text(stringResource(R.string.coach_work_gym)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("coach_search_gym"),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
            FilterChip(
                selected = draft.plansOnly,
                onClick = { change(draft.copy(plansOnly = !draft.plansOnly)) },
                label = { Text(stringResource(R.string.coach_search_plans_only)) },
                modifier = Modifier.testTag("coach_search_plans"),
            )
            FilterChip(
                selected = draft.homeVisits,
                onClick = { change(draft.copy(homeVisits = !draft.homeVisits)) },
                label = { Text(stringResource(R.string.coach_search_home_visits)) },
                modifier = Modifier.testTag("coach_search_home"),
            )
            FilterChip(
                selected = draft.privateTrainer,
                onClick = { change(draft.copy(privateTrainer = !draft.privateTrainer)) },
                label = { Text(stringResource(R.string.coach_search_private)) },
                modifier = Modifier.testTag("coach_search_private"),
            )
        }
        Button(
            onClick = { onEvent(CoachDirectoryEvent.Ui.SearchClicked) },
            modifier = Modifier.fillMaxWidth().testTag("coach_search_apply"),
        ) { Text(stringResource(R.string.coach_search_apply)) }
    }
}

/** Карточка тренера: фон шапки, который он выбрал, фото наполовину на нём, ниже имя и где работает. */
@Composable
private fun CoachItem(coach: CoachListItemUi, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("coach_item_${coach.id.raw}"),
        shape = RoundedCornerShape(Spacing.cardRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel1),
    ) {
      Column {
        androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxWidth().height(84.dp)) {
            CoachCoverBackground(coach.cover, Modifier.fillMaxWidth().height(56.dp))
            RemotePhoto(
                ref = coach.avatar,
                contentDescription = stringResource(R.string.content_avatar),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = Spacing.medium)
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Icon(FitIcons.Profile, contentDescription = null, modifier = Modifier.size(28.dp))
            }
        }
        Row(
            modifier = Modifier.padding(start = Spacing.medium, end = Spacing.medium, bottom = Spacing.medium, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.medium),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(coach.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(
                    coach.followersLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = FitThemeTokens.colors.emeraldAccent,
                )
                coach.workLabel?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                }
                coach.about?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
      }
    }
}
