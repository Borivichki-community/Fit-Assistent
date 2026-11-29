package dev.andre.nutritionist.android.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Сообщество поддержки в Telegram. */
const val SUPPORT_COMMUNITY_URL = "https://t.me/+APIe_OgEmCYxZDVi"

/** @return false, если на устройстве нет приложения для открытия ссылки. */
fun Context.openLink(uri: Uri): Boolean = try {
    startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
}
