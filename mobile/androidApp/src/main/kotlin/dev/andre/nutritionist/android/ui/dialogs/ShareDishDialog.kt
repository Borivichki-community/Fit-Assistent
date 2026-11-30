package dev.andre.nutritionist.android.ui.dialogs

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.links.appCardLinks
import dev.andre.nutritionist.domain.model.CardLinkFormat
import dev.andre.nutritionist.presentation.model.DishShare
import dev.andre.nutritionist.presentation.model.LinkShare

/** Выбор вида, в котором карточка уйдёт в другое приложение. */
@Composable
fun ShareDishDialog(
    share: DishShare,
    onDismiss: () -> Unit,
    cardLinks: CardLinkFormat = appCardLinks,
) {
    val context = LocalContext.current
    val chooserTitle = stringResource(R.string.detail_share)
    val url = share.link?.let(cardLinks::url)
    val textBody = if (url == null) {
        share.text
    } else {
        share.text + "\n\n" + stringResource(R.string.detail_share_open, url)
    }
    fun send(body: String) {
        onDismiss()
        context.sendText(subject = share.subject, body = body, chooserTitle = chooserTitle)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(chooserTitle) },
        text = {
            Column {
                Text(stringResource(R.string.detail_share_hint))
                if (url != null && share.isLinkPrivate) {
                    Text(
                        text = stringResource(R.string.share_link_private),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("share_private_hint"),
                    )
                }
                if (url != null) {
                    ShareOption(R.string.detail_share_link, "share_as_link") { send("${share.subject}\n$url") }
                }
                ShareOption(R.string.detail_share_text, "share_as_text") { send(textBody) }
                ShareOption(R.string.detail_share_json, "share_as_json") { send(share.json) }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

/** Профиль или план: отправляется только ссылка, о закрытой сначала предупреждаем. */
@Composable
fun ShareLinkDialog(
    share: LinkShare,
    onDismiss: () -> Unit,
    cardLinks: CardLinkFormat = appCardLinks,
) {
    val context = LocalContext.current
    val chooserTitle = stringResource(R.string.detail_share)
    val url = cardLinks.url(share.link) ?: return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(share.subject) },
        text = {
            Column {
                Text(url)
                if (share.isLinkPrivate) {
                    Text(
                        text = stringResource(R.string.share_link_private),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("share_private_hint"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    context.sendText(share.subject, "${share.subject}\n$url", chooserTitle)
                },
                modifier = Modifier.testTag("share_link_send"),
            ) { Text(chooserTitle) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
private fun ShareOption(label: Int, tag: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Text(stringResource(label))
    }
}

private fun Context.sendText(subject: String, body: String, chooserTitle: String) {
    val intent = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, body)
    startActivity(Intent.createChooser(intent, chooserTitle))
}
