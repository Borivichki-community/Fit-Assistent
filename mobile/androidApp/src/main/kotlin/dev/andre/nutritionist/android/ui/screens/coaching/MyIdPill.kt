package dev.andre.nutritionist.android.ui.screens.coaching

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.UserId

/** Что лежит в QR: ссылка приложения с ID и ролью владельца. */
internal object LinkQr {
    private const val PREFIX = "fitassistant://link?user="
    private const val ROLE = "&role="

    fun encode(userId: String, isCoach: Boolean): String = PREFIX + userId + ROLE + if (isCoach) "coach" else "client"

    /** ID из QR приложения или просто напечатанный ID; null — чужой код. */
    fun decode(raw: String): Scanned? {
        val text = raw.trim()
        if (text.startsWith(PREFIX)) {
            val rest = text.removePrefix(PREFIX)
            val id = rest.substringBefore(ROLE).takeIf { it.isNotBlank() } ?: return null
            return Scanned(UserId(id), isCoach = rest.substringAfter(ROLE, "") == "coach")
        }
        return null
    }

    data class Scanned(val userId: UserId, val isCoach: Boolean)
}

/**
 * Овальная плашка под поиском: «Мой ID», QR своего ID, камера для чужого QR, копирование и «Поделиться».
 * [onScanned] получает ID из отсканированного QR приложения.
 */
@Composable
internal fun MyIdPill(
    userId: String,
    isCoach: Boolean,
    onScanned: (LinkQr.Scanned) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val tokens = FitThemeTokens.colors
    var isQrOpen by rememberSaveable { mutableStateOf(false) }
    val copied = stringResource(R.string.student_coaching_id_copied)
    val notOurs = stringResource(R.string.my_id_scan_foreign)
    val scanFailed = stringResource(R.string.my_id_scan_failed)
    val shareTitle = stringResource(R.string.my_id_share_text)
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, tokens.glassBorderLevel2),
        modifier = modifier.fillMaxWidth().testTag("my_id_pill"),
    ) {
        Row(
            modifier = Modifier.padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.my_id_label),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = tokens.emeraldAccent,
                )
                Text(
                    userId,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                    modifier = Modifier.testTag("my_id_value"),
                )
            }
            PillButton(FitIcons.Copy, stringResource(R.string.student_coaching_copy_id), "my_id_copy") {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("id", userId))
                onMessage(copied)
            }
            PillButton(FitIcons.Share, stringResource(R.string.profile_share), "my_id_share") {
                val text = "$shareTitle ${LinkQr.encode(userId, isCoach)}"
                val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                runCatching { context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            PillButton(FitIcons.Barcode, stringResource(R.string.my_id_show_qr), "my_id_qr") { isQrOpen = true }
            PillButton(FitIcons.Camera, stringResource(R.string.my_id_scan), "my_id_scan", filled = true) {
                // Сканер Google: камера открывается без отдельного разрешения приложения.
                val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                GmsBarcodeScanning.getClient(context, options).startScan()
                    .addOnSuccessListener { barcode ->
                        val scanned = barcode.rawValue?.let(LinkQr::decode)
                        if (scanned == null || scanned.userId.raw == userId) onMessage(notOurs) else onScanned(scanned)
                    }
                    .addOnFailureListener { onMessage(scanFailed) }
            }
        }
    }
    if (isQrOpen) MyQrDialog(userId, isCoach) { isQrOpen = false }
}

@Composable
private fun PillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tag: String,
    filled: Boolean = false,
    onClick: () -> Unit,
) {
    val accent = FitThemeTokens.colors.emeraldAccent
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp).testTag(tag)) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(if (filled) accent else accent.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = label, tint = if (filled) Color.Black else accent, modifier = Modifier.size(18.dp)) }
    }
}

@Composable
private fun MyQrDialog(userId: String, isCoach: Boolean, onDismiss: () -> Unit) {
    val bitmap = remember(userId, isCoach) { qrBitmap(LinkQr.encode(userId, isCoach)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.my_id_qr_title)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                Box(
                    modifier = Modifier.background(Color.White, RoundedCornerShape(16.dp)).padding(12.dp),
                ) {
                    Image(bitmap = bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.size(220.dp).testTag("my_id_qr_image"))
                }
                Text(
                    stringResource(if (isCoach) R.string.my_id_qr_hint_coach else R.string.my_id_qr_hint_client),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } },
    )
}

private fun qrBitmap(text: String, size: Int = 512): Bitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
    val pixels = IntArray(size * size) { index ->
        if (matrix[index % size, index / size]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}

/** Подтверждение после сканирования: что откроется тренеру или что тренер запросит у клиента. */
@Composable
internal fun ScannedLinkDialog(
    scanned: LinkQr.Scanned,
    iAmCoach: Boolean,
    onConfirm: (shareDiary: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var diary by rememberSaveable { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (iAmCoach) R.string.my_id_scanned_client_title else R.string.my_id_scanned_coach_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                Text(
                    stringResource(if (iAmCoach) R.string.my_id_scanned_client_text else R.string.my_id_scanned_coach_text),
                    style = MaterialTheme.typography.bodyMedium,
                )
                dev.andre.nutritionist.android.ui.components.FitSwitchRow(
                    title = stringResource(if (iAmCoach) R.string.my_id_ask_diary else R.string.my_id_give_diary),
                    checked = diary,
                    onCheckedChange = { diary = it },
                )
                Text(
                    stringResource(R.string.coach_offer_confirm_later),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(diary) }, modifier = Modifier.testTag("my_id_scanned_confirm")) {
                Text(stringResource(if (iAmCoach) R.string.my_id_invite else R.string.coach_offer_confirm_send))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.coach_feedback_cancel)) } },
    )
}
