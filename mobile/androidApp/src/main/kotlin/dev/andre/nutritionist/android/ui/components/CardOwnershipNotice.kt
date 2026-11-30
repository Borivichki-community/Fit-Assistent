package dev.andre.nutritionist.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R

/** Пояснение, чья это карточка, и переход к своей версии. */
@Composable
fun CardOwnershipNotice(
    notice: String?,
    hasOwnCopy: Boolean,
    canMakeOwnCopy: Boolean,
    isEnabled: Boolean,
    onOpenOwnCopy: () -> Unit,
    onMakeOwnCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (notice == null && !canMakeOwnCopy) return
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (notice != null) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().testTag("card_ownership_notice"),
            ) {
                Text(
                    text = notice,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        if (hasOwnCopy) {
            OutlinedButton(
                onClick = onOpenOwnCopy,
                enabled = isEnabled,
                modifier = Modifier.fillMaxWidth().testTag("card_open_own_copy"),
            ) { Text(stringResource(R.string.detail_open_own_copy)) }
        }
        if (canMakeOwnCopy) {
            OutlinedButton(
                onClick = onMakeOwnCopy,
                enabled = isEnabled,
                modifier = Modifier.fillMaxWidth().testTag("card_make_own_copy"),
            ) { Text(stringResource(R.string.detail_make_own_copy)) }
        }
    }
}
