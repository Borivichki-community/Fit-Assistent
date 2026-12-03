package dev.andre.nutritionist.android

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.progressindicator.LinearProgressIndicator
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.diagnostics.LastCrash
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import dev.andre.nutritionist.domain.settings.showsFestiveDecor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

/**
 * Адаптивный сплэш-экран приложения «Fit Assistant» с поддержкой светлой и тёмной тем.
 * Выполняет проверку статуса авторизации и бесшовный переход в [MainActivity].
 */
@SuppressLint("CustomSplashScreen")
class SplashActivity : ComponentActivity() {

    private val authRepository: AuthRepository by inject()
    private val settingsRepository: AppSettingsRepository by inject()
    private var splashDuration = SPLASH_DURATION_MS // mutable by design: дольше, пока видна гирлянда

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        // После падения украшения выключаются: приложение должно открыться, а вернуть их можно в настройках.
        val crashed = LastCrash.read(this) != null
        if (crashed && settingsRepository.settings.value.festiveEffectsEnabled) {
            runBlocking { settingsRepository.update { it.copy(festiveEffectsEnabled = false) } }
        }
        if (settingsRepository.settings.value.showsFestiveDecor()) {
            showGarland()
            showSnowman()
        }

        val ivLogo = findViewById<ImageView>(R.id.ivSplashLogo)
        val tvTitle = findViewById<TextView>(R.id.tvSplashTitle)
        val tvSubtitle = findViewById<TextView>(R.id.tvSplashSubtitle)
        val progressIndicator = findViewById<LinearProgressIndicator>(R.id.progressIndicator)

        // Начальное состояние для плавного появления
        ivLogo.alpha = 0f
        ivLogo.scaleX = 0.95f
        ivLogo.scaleY = 0.95f

        tvTitle.alpha = 0f
        tvTitle.scaleX = 0.95f
        tvTitle.scaleY = 0.95f

        tvSubtitle.alpha = 0f
        tvSubtitle.scaleX = 0.95f
        tvSubtitle.scaleY = 0.95f

        progressIndicator?.alpha = 0f

        // Анимация 0 -> 1 и масштаб 0.95 -> 1.0 за 600 мс с DecelerateInterpolator
        ivLogo.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(ANIM_DURATION_MS)
            .setInterpolator(DecelerateInterpolator())
            .start()

        tvTitle.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(ANIM_DURATION_MS)
            .setInterpolator(DecelerateInterpolator())
            .start()

        tvSubtitle.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(ANIM_DURATION_MS)
            .setInterpolator(DecelerateInterpolator())
            .start()

        progressIndicator?.animate()
            ?.alpha(1f)
            ?.setDuration(ANIM_DURATION_MS)
            ?.setInterpolator(DecelerateInterpolator())
            ?.start()

        val debugBuild = applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (debugBuild && Build.VERSION.SDK_INT >= 37 && !hasLocalNetworkAccess()) {
            if (savedInstanceState == null) requestNetwork.launch(localNetworkPermission)
        } else {
            continueStartup()
        }
    }

    private fun showGarland() {
        val garland = findViewById<View>(R.id.garland)
        garland.visibility = View.VISIBLE
        // Нить начинается под строкой состояния, а не поверх часов.
        // Через AndroidX: прямой вызов getInsets есть только с Android 11 и ронял приложение раньше.
        ViewCompat.setOnApplyWindowInsetsListener(garland) { view, insets ->
            view.translationY = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top.toFloat()
            insets
        }
        splashDuration = FESTIVE_SPLASH_DURATION_MS
    }

    /** Значок уступает место снеговику, головой которого он становится. */
    private fun showSnowman() {
        val logo = findViewById<ImageView>(R.id.ivSplashLogo)
        val metrics = resources.displayMetrics
        val height = minOf(
            (SNOWMAN_HEIGHT_DP * metrics.density).toInt(),
            (metrics.heightPixels * SNOWMAN_SCREEN_SHARE).toInt(),
        )
        logo.layoutParams = logo.layoutParams.apply {
            this.height = height
            width = metrics.widthPixels * 3 / 4
        }
        logo.visibility = View.INVISIBLE
        findViewById<View>(R.id.snowman).visibility = View.VISIBLE
    }

    private val localNetworkPermission = "android.permission.ACCESS_LOCAL_NETWORK"

    private fun hasLocalNetworkAccess() =
        checkSelfPermission(localNetworkPermission) == android.content.pm.PackageManager.PERMISSION_GRANTED

    private val openSettings = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) {
        if (hasLocalNetworkAccess()) continueStartup() else showNetworkDialog()
    }

    private val requestNetwork = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) continueStartup() else showNetworkDialog()
    }

    private fun showNetworkDialog() {
        val retry = shouldShowRequestPermissionRationale(localNetworkPermission)
        android.app.AlertDialog.Builder(this)
            .setTitle("Доступ к локальной сети")
            .setMessage("Для входа и связи с локальным сервером разрешите приложению доступ к локальной сети.")
            .setPositiveButton(if (retry) "Запросить снова" else "Открыть настройки") { _, _ ->
                if (retry) requestNetwork.launch(localNetworkPermission)
                else openSettings.launch(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", packageName, null)))
            }
            .setNegativeButton("Выйти") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun continueStartup() {
        // Проверка авторизации и прогрев Keystore-хранилища выполняются вне Main-потока
        lifecycleScope.launch {
            val isAuth = withContext(Dispatchers.IO) {
                runCatching { authRepository.isAuthenticated() }.getOrDefault(defaultValue = false)
            }
            delay(splashDuration)
            val report = LastCrash.read(this@SplashActivity)
            if (report == null) navigateToMain(isAuth) else showCrashReport(report) { navigateToMain(isAuth) }
        }
    }

    /** Отчёт о прошлом падении: его можно скопировать и переслать. */
    private fun showCrashReport(report: String, onClose: () -> Unit) {
        val close = {
            LastCrash.forget(this)
            onClose()
        }
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.crash_report_title)
            .setMessage(getString(R.string.crash_report_hint) + "\n\n" + report)
            .setPositiveButton(R.string.crash_report_copy) { _, _ ->
                val clipboard = getSystemService(ClipboardManager::class.java)
                clipboard.setPrimaryClip(ClipData.newPlainText("crash", report))
                close()
            }
            .setNegativeButton(R.string.crash_report_continue) { _, _ -> close() }
            .setCancelable(false)
            .show()
    }

    private fun navigateToMain(isAuth: Boolean) {
        val intent = Intent(this, MainActivity::class.java).apply {
            val destination = if (isAuth) {
                AppDestination.PostAuth.route
            } else {
                AppDestination.Auth.route
            }
            putExtra(MainActivity.EXTRA_START_DESTINATION, destination)
        }
        startActivity(intent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                OVERRIDE_TRANSITION_OPEN,
                R.anim.fade_in,
                R.anim.fade_out,
            )
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.fade_in, R.anim.fade_out)
        }

        finish()
    }

    companion object {
        private const val ANIM_DURATION_MS = 600L
        private const val SPLASH_DURATION_MS = 1200L
        private const val FESTIVE_SPLASH_DURATION_MS = 3400L
        private const val SNOWMAN_HEIGHT_DP = 400f
        private const val SNOWMAN_SCREEN_SHARE = 0.5f
    }
}
