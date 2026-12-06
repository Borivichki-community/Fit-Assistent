package dev.andre.nutritionist.android

import androidx.navigation.compose.currentBackStackEntryAsState
import dev.andre.nutritionist.android.ui.components.LegalGateDialog
import dev.andre.nutritionist.presentation.legal.LegalEvent
import dev.andre.nutritionist.presentation.legal.LegalViewModel
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import dev.andre.nutritionist.android.work.NotificationsWorker
import kotlinx.coroutines.launch
import dev.andre.nutritionist.android.media.PhotoLoader
import dev.andre.nutritionist.android.media.LocalPhotoLoader
import androidx.compose.runtime.CompositionLocalProvider
import org.koin.core.context.GlobalContext
import dev.andre.nutritionist.domain.settings.ThemeMode
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import dev.andre.nutritionist.domain.settings.AppLanguage
import dev.andre.nutritionist.android.settings.AppLocale
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import dev.andre.nutritionist.android.ui.festive.FestiveEffects
import dev.andre.nutritionist.android.ui.festive.LocalFestive
import dev.andre.nutritionist.android.ui.festive.SnowfallOverlay
import dev.andre.nutritionist.domain.settings.showsFestiveDecor
import androidx.activity.SystemBarStyle
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation.compose.rememberNavController
import dev.andre.nutritionist.android.auth.AuthEvent
import dev.andre.nutritionist.android.links.PendingCardLinks
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.auth.AuthViewModel
import dev.andre.nutritionist.android.diagnostics.AppTelemetry
import dev.andre.nutritionist.android.ui.components.LocalTelemetryChoice
import dev.andre.nutritionist.android.ui.components.TelemetryChoice
import dev.andre.nutritionist.android.ui.components.TelemetryChoiceDialog
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.android.navigation.AppNavHost
import dev.andre.nutritionist.android.ui.theme.FitAssistantTheme
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : ComponentActivity() {

    private val authViewModel: AuthViewModel by viewModel()
    private val authRepository: AuthRepository by inject()
    private val settingsRepository: AppSettingsRepository by inject()
    private val photoLoader: PhotoLoader by inject()
    private val pendingCardLinks: PendingCardLinks by inject()
    private val socialRepository: SocialRepository by inject()
    private val legalViewModel: LegalViewModel by viewModel()
    private var contactsRegistered = false // mutable by design: один раз за запуск экрана
    private var openNotificationsRequested by mutableStateOf(false)
    private var openInboxRequested by mutableStateOf(false)
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            // Накопившиеся уведомления показываются сразу, а не со следующей периодической проверкой.
            if (granted) NotificationsWorker.checkNow(applicationContext)
        }

    override fun attachBaseContext(newBase: Context) {
        val language = GlobalContext.getOrNull()?.get<AppSettingsRepository>()?.settings?.value?.language
            ?: AppLanguage.SYSTEM
        super.attachBaseContext(AppLocale.wrap(newBase, language))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleAuthRedirect(intent)
        if (savedInstanceState == null) handleNotificationRequest(intent)

        setContent {
            val settings by settingsRepository.settings.collectAsState()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Значки системных панелей должны читаться и при теме, отличной от системной.
            LaunchedEffect(darkTheme) {
                val style = SystemBarStyle.auto(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                ) { darkTheme }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            FitAssistantTheme(darkTheme = darkTheme) {
                val festive = remember { FestiveEffects() }
                CompositionLocalProvider(
                    LocalPhotoLoader provides photoLoader,
                    LocalFestive provides festive.takeIf { settings.showsFestiveDecor() },
                    LocalTelemetryChoice provides
                        TelemetryChoice(settings.telemetryEnabled, ::chooseTelemetry).takeIf { AppTelemetry.isConfigured },
                ) {
                    val navController = rememberNavController()
                    // Начальный экран выбирается один раз: новое намерение (ссылка, уведомление)
                    // не должно пересобирать навигацию уже открытого приложения.
                    val startDestination = remember {
                        intent.getStringExtra(EXTRA_START_DESTINATION) ?: if (authRepository.isAuthenticated()) {
                            AppDestination.PostAuth.route
                        } else {
                            AppDestination.Auth.route
                        }
                    }

                    val cardLink by pendingCardLinks.link.collectAsState()

                    Box(modifier = Modifier.fillMaxSize(), propagateMinConstraints = true) {
                        AppNavHost(
                            navController = navController,
                            startDestination = startDestination,
                            authViewModel = authViewModel,
                            authRepository = authRepository,
                            openNotificationsRequested = openNotificationsRequested,
                            onNotificationsOpened = { openNotificationsRequested = false },
                            openInboxRequested = openInboxRequested,
                            onInboxOpened = { openInboxRequested = false },
                            onMainScreenShown = {
                                askForNotificationsOnce()
                                registerContactsOnce()
                            },
                            cardLink = cardLink,
                            onCardLinkOpened = pendingCardLinks::consume,
                        )
                        if (settings.showsFestiveDecor()) SnowfallOverlay(festive)
                    }

                    val signedIn by authRepository.observeAuthState()
                        .collectAsState(initial = authRepository.isAuthenticated())
                    val entry by navController.currentBackStackEntryAsState()
                    val route = entry?.destination?.route
                    LaunchedEffect(signedIn, route) {
                        val userId = authRepository.getUserId()
                        legalViewModel.dispatch(
                            if (signedIn && userId != null) {
                                LegalEvent.Ui.SessionOpened(userId)
                            } else {
                                LegalEvent.Ui.SessionClosed
                            },
                        )
                    }
                    val legal by legalViewModel.state.collectAsState()
                    val isSigningIn = route == AppDestination.Auth.route || route == AppDestination.SignUp.route

                    // Окна по очереди: сначала согласие, без него приложением не пользуются.
                    if (signedIn && legal.isRequired && !isSigningIn) {
                        LegalGateDialog(
                            state = legal,
                            onEvent = legalViewModel::dispatch,
                            onLogout = { authViewModel.dispatch(AuthEvent.Ui.LogoutClicked) },
                        )
                    } else if (AppTelemetry.isConfigured && !settings.telemetryAsked && !isSigningIn) {
                        TelemetryChoiceDialog(onChosen = ::chooseTelemetry)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAuthRedirect(intent)
        handleNotificationRequest(intent)
    }

    private fun chooseTelemetry(isAllowed: Boolean) {
        lifecycleScope.launch {
            settingsRepository.update { it.copy(telemetryEnabled = isAllowed, telemetryAsked = true) }
        }
    }

    /**
     * Без этого разрешения (Android 13+) напоминания и уведомления тренера и клиента молча не показываются.
     * Спрашиваем один раз после входа; дальше разрешение меняется в настройках уведомлений и системы.
     */
    private fun askForNotificationsOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        if (settingsRepository.settings.value.notificationPermissionAsked) return
        lifecycleScope.launch {
            settingsRepository.update { it.copy(notificationPermissionAsked = true) }
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** Сервер узнаёт имя и адрес из токена, чтобы человека можно было найти по почте. */
    private fun registerContactsOnce() {
        if (contactsRegistered) return
        contactsRegistered = true
        lifecycleScope.launch {
            socialRepository.updateMyPublicProfile(displayName = authRepository.getUserDisplayName())
        }
    }

    private fun handleNotificationRequest(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_NOTIFICATIONS, false) == true) openNotificationsRequested = true
        if (intent?.getBooleanExtra(EXTRA_OPEN_INBOX, false) == true) openInboxRequested = true
    }

    private fun handleAuthRedirect(intent: Intent?) {
        val data = intent?.data
        if (data != null && data.scheme == BuildConfig.AUTH_REDIRECT.substringBefore(':') && data.host == "oauth2redirect") {
            val response = Intent(intent)
            intent.data = null
            authViewModel.dispatch(AuthEvent.Ui.AuthResponseReceived(response))
        }
    }

    companion object {
        const val EXTRA_START_DESTINATION = "extra_start_destination"
        const val EXTRA_OPEN_NOTIFICATIONS = "extra_open_notifications"
        const val EXTRA_OPEN_INBOX = "extra_open_inbox"
    }
}
