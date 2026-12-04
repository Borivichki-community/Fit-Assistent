package dev.andre.nutritionist.android.ui.screens.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.FitSwitchRow
import dev.andre.nutritionist.android.ui.components.RemotePhoto
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.components.rememberPhotoPicker
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.progressphotos.ProgressPhotosEvent
import dev.andre.nutritionist.presentation.progressphotos.ProgressPhotosUiState
import dev.andre.nutritionist.presentation.progressphotos.ProgressPhotosViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
fun ProgressPhotosRoute(
    userId: UserId,
    isOwn: Boolean,
    viewModel: ProgressPhotosViewModel = koinViewModel(key = "photos_${userId.raw}"),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pick = rememberPhotoPicker { viewModel.dispatch(ProgressPhotosEvent.Ui.PhotoPicked(it)) }
    LaunchedEffect(userId) { viewModel.dispatch(ProgressPhotosEvent.Ui.Load(userId, isOwn)) }
    ProgressPhotosSection(state, viewModel::dispatch, pick)
}

/** Фото по дням; своё можно добавить, удалить и открыть тренеру. */
@Composable
fun ProgressPhotosSection(
    state: ProgressPhotosUiState,
    onEvent: (ProgressPhotosEvent.Ui) -> Unit,
    onPickPhoto: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Text(
            stringResource(R.string.progress_photos_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
        if (state.canEdit) {
            FitSwitchRow(
                title = stringResource(R.string.progress_photos_share),
                subtitle = stringResource(R.string.progress_photos_share_hint),
                checked = state.sharedWithCoach,
                onCheckedChange = { onEvent(ProgressPhotosEvent.Ui.SharingChanged(it)) },
                enabled = state.canShare,
                modifier = Modifier.testTag("progress_photos_share"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                state.poses.forEach { option ->
                    FilterChip(
                        selected = option.selected,
                        onClick = { onEvent(ProgressPhotosEvent.Ui.PoseSelected(option.pose)) },
                        label = { Text(option.label) },
                    )
                }
            }
            Button(
                onClick = onPickPhoto,
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth().testTag("progress_photos_add"),
            ) {
                Text(stringResource(if (state.isBusy) R.string.progress_photos_sending else R.string.progress_photos_add))
            }
        }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (state.canRetryUpload) {
            OutlinedButton(
                onClick = { onEvent(ProgressPhotosEvent.Ui.RetryUpload) },
                modifier = Modifier.fillMaxWidth().testTag("progress_photos_retry"),
            ) { Text(stringResource(R.string.progress_photos_retry)) }
        }
        state.days.forEach { day ->
            Text(day.label, style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                day.photos.forEach { photo ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        RemotePhoto(
                            ref = photo.ref,
                            contentDescription = photo.poseLabel,
                            modifier = Modifier
                                .width(120.dp)
                                .height(160.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            Icon(FitIcons.Profile, contentDescription = null)
                        }
                        Text(photo.poseLabel, style = MaterialTheme.typography.labelMedium)
                        if (state.canEdit) {
                            TextButton(
                                onClick = { onEvent(ProgressPhotosEvent.Ui.DeleteClicked(photo.id)) },
                                enabled = !state.isBusy,
                            ) { Text(stringResource(R.string.progress_photos_delete)) }
                        }
                    }
                }
            }
        }
        if (!state.canEdit && !state.isLoading) {
            TextButton(onClick = { onEvent(ProgressPhotosEvent.Ui.Refresh) }) {
                Text(stringResource(R.string.progress_photos_refresh))
            }
        }
    }
    if (state.isDeleteAsked) {
        AlertDialog(
            onDismissRequest = { onEvent(ProgressPhotosEvent.Ui.DeleteDismissed) },
            title = { Text(stringResource(R.string.progress_photos_delete_title)) },
            confirmButton = {
                TextButton(
                    onClick = { onEvent(ProgressPhotosEvent.Ui.DeleteConfirmed) },
                    modifier = Modifier.testTag("progress_photos_delete_confirm"),
                ) { Text(stringResource(R.string.progress_photos_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { onEvent(ProgressPhotosEvent.Ui.DeleteDismissed) }) {
                    Text(stringResource(R.string.progress_photos_cancel))
                }
            },
        )
    }
}
