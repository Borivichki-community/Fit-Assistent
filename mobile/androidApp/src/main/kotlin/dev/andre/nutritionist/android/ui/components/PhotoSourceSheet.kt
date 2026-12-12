package dev.andre.nutritionist.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens

/** Шторка «Добавить фото»: камера, галерея и, если фото уже есть, удаление — крупными плитками. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhotoSourceSheet(
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onRemove: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        PhotoSourceSheetContent(onCamera, onGallery, onRemove, onDismiss)
    }
}

/** Содержимое шторки отдельно от окна: его можно снять снимком и проверить тестом. */
@Composable
internal fun PhotoSourceSheetContent(
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onRemove: (() -> Unit)?,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 16.dp)
            .testTag("photo_source_sheet"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(if (onRemove != null) R.string.photo_change else R.string.photo_source_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.photo_source_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val accent = FitThemeTokens.colors.emeraldAccent
            PhotoSourceTile(
                icon = FitIcons.Camera,
                title = stringResource(R.string.photo_source_camera_short),
                subtitle = stringResource(R.string.photo_source_camera_desc),
                tint = accent,
                onClick = onCamera,
                modifier = Modifier.weight(1f).testTag("photo_source_camera"),
            )
            PhotoSourceTile(
                icon = FitIcons.Gallery,
                title = stringResource(R.string.photo_source_gallery_short),
                subtitle = stringResource(R.string.photo_source_gallery_desc),
                tint = accent,
                onClick = onGallery,
                modifier = Modifier.weight(1f).testTag("photo_source_gallery"),
            )
            if (onRemove != null) {
                PhotoSourceTile(
                    icon = FitIcons.Trash,
                    title = stringResource(R.string.photo_source_remove_short),
                    subtitle = stringResource(R.string.photo_source_remove_desc),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = onRemove,
                    modifier = Modifier.weight(1f).testTag("photo_source_remove"),
                )
            }
        }
        OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel1.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("photo_source_cancel"),
        ) {
            Text(stringResource(R.string.common_cancel), color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun PhotoSourceTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.heightIn(min = 116.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (tint == MaterialTheme.colorScheme.error) tint else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}
