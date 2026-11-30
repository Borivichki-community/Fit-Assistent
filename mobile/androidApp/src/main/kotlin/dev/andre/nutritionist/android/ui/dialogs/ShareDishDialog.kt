package dev.andre.nutritionist.android.ui.dialogs

import android.content.Context
import android.content.Intent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.presentation.model.DishShare

/** Выбор вида, в котором карточка уйдёт в другое приложение. */
@Composable
fun ShareDishDialog(
    share: DishShare,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val chooserTitle = stringResource(R.string.detail_share)
    fun send(body: String) {
        onDismiss()
        context.sendText(subject = share.subject, body = body, chooserTitle = chooserTitle)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.detail_share)) },
        text = { Text(stringResource(R.string.detail_share_hint)) },
        confirmButton = {
            TextButton(onClick = { send(share.text) }, modifier = Modifier.testTag("share_as_text")) {
                Text(stringResource(R.string.detail_share_text))
            }
        },
        dismissButton = {
            TextButton(onClick = { send(share.json) }, modifier = Modifier.testTag("share_as_json")) {
                Text(stringResource(R.string.detail_share_json))
            }
        },
    )
}

private fun Context.sendText(subject: String, body: String, chooserTitle: String) {
    val intent = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, body)
    startActivity(Intent.createChooser(intent, chooserTitle))
}
