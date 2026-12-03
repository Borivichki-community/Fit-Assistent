package dev.andre.nutritionist.android.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import dev.andre.nutritionist.android.MainActivity
import dev.andre.nutritionist.android.R

enum class NotificationChannelKind(val id: String) {
    ALERTS("fit_alerts"),
    REMINDERS("fit_reminders"),
}

/** Показывает системные уведомления, открывающие входящие или экран уведомлений приложения. */
class SystemNotifier(private val context: Context) {

    private val manager: NotificationManager = context.getSystemService(NotificationManager::class.java)

    fun canPost(): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && manager.areNotificationsEnabled()
    }

    /** @return false, если система не даёт показывать уведомления. */
    fun show(
        channel: NotificationChannelKind,
        key: String,
        title: String,
        body: String,
        opensInbox: Boolean = false,
    ): Boolean {
        if (!canPost()) return false
        ensureChannel(channel)
        val openApp = Intent(context, MainActivity::class.java)
            .putExtra(
                if (opensInbox) MainActivity.EXTRA_OPEN_INBOX else MainActivity.EXTRA_OPEN_NOTIFICATIONS,
                true,
            )
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pendingIntent = PendingIntent.getActivity(
            context,
            key.hashCode(),
            openApp,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = Notification.Builder(context, channel.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        manager.notify(key.hashCode(), notification)
        return true
    }

    private fun ensureChannel(channel: NotificationChannelKind) {
        val name = context.getString(
            when (channel) {
                NotificationChannelKind.ALERTS -> R.string.notifications_channel_alerts
                NotificationChannelKind.REMINDERS -> R.string.notifications_channel_reminders
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(channel.id, name, NotificationManager.IMPORTANCE_DEFAULT),
        )
    }
}
