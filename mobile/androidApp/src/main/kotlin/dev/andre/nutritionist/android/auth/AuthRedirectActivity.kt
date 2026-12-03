package dev.andre.nutritionist.android.auth

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import dev.andre.nutritionist.android.BuildConfig
import dev.andre.nutritionist.android.MainActivity

class AuthRedirectActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val callback = intent.data
        if (callback?.scheme == BuildConfig.AUTH_REDIRECT.substringBefore(':') && callback.host == "oauth2redirect") {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setData(callback)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
        finish()
    }
}
