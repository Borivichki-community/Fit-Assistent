package dev.andre.nutritionist.android.ui.screens.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.CircleIconButton
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.presentation.progress.ProgressEvent
import dev.andre.nutritionist.presentation.progress.ProgressUiState

/** «Мой прогресс» клиента: отметки по дням и их динамика. */
@Composable
fun ProgressScreen(
    state: ProgressUiState,
    onEvent: (ProgressEvent.Ui) -> Unit,
    onBackClick: () -> Unit,
    onSwitchRole: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    photos: @Composable () -> Unit = {},
) {
    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("progress_list"),
            contentPadding = PaddingValues(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.medium),
        ) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleIconButton(
                        icon = FitIcons.ChevronLeft,
                        contentDescription = stringResource(R.string.common_back),
                        onClick = onBackClick,
                    )
                    Text(stringResource(R.string.progress_title), style = MaterialTheme.typography.headlineSmall)
                }
            }
            state.notice?.let { notice ->
                item { ProgressNotice(notice, state.isRefreshing) { onEvent(ProgressEvent.Ui.Refresh) } }
            }
            if (state.canEdit) {
                item {
                    Button(
                        onClick = { onEvent(ProgressEvent.Ui.AddClicked) },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("progress_add"),
                    ) {
                        Text(stringResource(R.string.progress_add))
                    }
                }
            }
            when (val content = state.content) {
                ProgressUiState.Content.Loading -> item { LoadingContent(Modifier.fillMaxWidth().height(160.dp)) }

                is ProgressUiState.Content.Empty -> item {
                    Text(content.message, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                is ProgressUiState.Content.Success -> {
                    item { ProgressDynamics(content) { onEvent(ProgressEvent.Ui.MetricSelected(it)) } }
                    item {
                        Text(
                            stringResource(R.string.progress_history),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    items(content.days, key = { it.day.toString() }) { day ->
                        ProgressDayCard(day, onClick = { onEvent(ProgressEvent.Ui.DayClicked(day.day)) })
                    }
                }
            }
            item { photos() }
            item {
                OutlinedButton(onClick = onSwitchRole, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.coaching_switch_role))
                }
            }
        }
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
    state.editor?.let { ProgressEditorDialog(it, onEvent) }
}
