package dev.andre.nutritionist.android.links

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import dev.andre.nutritionist.android.MainActivity
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.SplashActivity
import org.koin.android.ext.android.inject

/** Принимает ссылку извне, запоминает карточку и поднимает приложение. */
class CardLinkActivity : Activity() {

    private val pendingLinks: PendingCardLinks by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = intent.data?.let { appCardLinks.parse(it.toString()) }
        if (link == null) {
            Toast.makeText(this, R.string.card_link_unknown, Toast.LENGTH_LONG).show()
        } else {
            pendingLinks.offer(link)
        }
        startActivity(appIntent())
        finish()
    }

    /**
     * Открытый главный экран выходит вперёд без копии поверх него; иначе приложение
     * запускается как обычно, через заставку.
     */
    private fun appIntent(): Intent {
        val isOpen = getSystemService(ActivityManager::class.java).appTasks.any {
            it.taskInfo?.baseActivity?.className == MainActivity::class.java.name
        }
        return if (isOpen) {
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
        } else {
            Intent(this, SplashActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
    }
}
