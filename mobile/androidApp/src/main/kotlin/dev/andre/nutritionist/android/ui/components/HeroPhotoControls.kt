package dev.andre.nutritionist.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.PhotoRef

/** Фото карточки и действия над ним на крупном изображении экрана деталей. */
data class HeroPhoto(
    val ref: PhotoRef? = null,
    val isBusy: Boolean = false,
    /** null, если менять фото нельзя. */
    val onPick: (() -> Unit)? = null,
    val onRemove: (() -> Unit)? = null,
    val showSaveFirstHint: Boolean = false,
)

@Composable
internal fun HeroPhotoControls(
    photo: HeroPhoto,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        if (photo.isBusy) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp,
                color = FitThemeTokens.colors.emeraldAccent,
            )
        }
        val onRemove = photo.onRemove
        if (onRemove != null && photo.ref != null && !photo.isBusy) {
            CircleIconButton(
                icon = FitIcons.Trash,
                contentDescription = stringResource(R.string.photo_remove),
                onClick = onRemove,
                modifier = Modifier.testTag("photo_remove_button"),
            )
        }
        val onPick = photo.onPick
        if (onPick != null) {
            Surface(
                onClick = onPick,
                enabled = !photo.isBusy,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
                contentColor = FitThemeTokens.colors.emeraldAccent,
                border = BorderStroke(1.dp, FitThemeTokens.colors.emeraldAccent.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("photo_pick_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(FitIcons.Camera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        text = stringResource(
                            if (photo.ref == null) R.string.photo_add else R.string.photo_change,
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        } else if (photo.showSaveFirstHint) {
            Text(
                text = stringResource(R.string.photo_after_save),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
