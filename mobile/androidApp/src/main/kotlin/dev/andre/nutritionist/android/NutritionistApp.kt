package dev.andre.nutritionist.android

import dev.andre.nutritionist.android.work.NotificationsWorker
import android.app.Application
import dev.andre.nutritionist.android.settings.SharedPreferencesAppSettingsRepository
import dev.andre.nutritionist.domain.settings.AppSettings
import ru.ok.tracer.HasTracerConfiguration
import ru.ok.tracer.HasTracerSystemInfo
import ru.ok.tracer.TracerConfiguration
import ru.ok.tracer.crash.report.CrashFreeConfiguration
import ru.ok.tracer.crash.report.CrashReportConfiguration
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.diagnostics.AppJournal
import dev.andre.nutritionist.android.diagnostics.AppTelemetry
import dev.andre.nutritionist.android.diagnostics.LastCrash
import dev.andre.nutritionist.android.di.androidAppModule
import dev.andre.nutritionist.di.initKoin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import dev.andre.nutritionist.domain.repository.ErrorReportRepository
import dev.andre.nutritionist.domain.sync.SyncScheduler

class NutritionistApp : Application(), HasTracerConfiguration, HasTracerSystemInfo {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Вызывается Tracer один раз при старте процесса, до [onCreate], поэтому выбор пользователя читается прямо из
     * файла настроек. Смена переключателя во время работы выключает отправку сразу через [AppTelemetry].
     */
    override val tracerConfiguration: List<TracerConfiguration>
        get() {
            val preferences = getSharedPreferences(SharedPreferencesAppSettingsRepository.FILE_NAME, MODE_PRIVATE)
            val allowed = preferences.getBoolean(SharedPreferencesAppSettingsRepository.KEY_TELEMETRY_ASKED, false) &&
                preferences.getBoolean(SharedPreferencesAppSettingsRepository.KEY_TELEMETRY, AppSettings().telemetryEnabled)
            return listOf(
                CrashReportConfiguration.build { setEnabled(allowed) },
                CrashFreeConfiguration.build { setEnabled(allowed) },
            )
        }

    /** Что Tracer прикладывает к каждому сбою сверх сведений об устройстве. */
    override val tracerSystemInfo: Map<String, String>
        get() = mapOf("server" to BuildConfig.DEV_BACKEND_HOST, "version" to BuildConfig.VERSION_NAME)

    override fun onCreate() {
        super.onCreate()
        AppJournal.start(this)
        AppTelemetry.start(this)
        keepLastCrash()
        if (GlobalContext.getOrNull() == null) {
            initKoin {
                androidContext(this@NutritionistApp)
                modules(androidAppModule)
            }
        }
        // Фоновый прогрев хранилища входа и Android Keystore до обращения в MainActivity
        appScope.launch {
            runCatching { GlobalContext.getOrNull()?.get<AuthRepository>()?.isAuthenticated() }
        }
        installCrashReports()
        followTelemetrySwitch()
        // WorkManager недоступен в части unit-тестов, а запуск приложения от него не зависит.
        runCatching { NotificationsWorker.schedule(this) }
    }

    /** Отказ от статистики в настройках сразу выключает отправку в Firebase. */
    private fun followTelemetrySwitch() {
        val settings = GlobalContext.getOrNull()?.getOrNull<AppSettingsRepository>() ?: return
        appScope.launch {
            settings.settings.map { it.telemetryEnabled && it.telemetryAsked }
                .distinctUntilChanged()
                .collect { AppTelemetry.setEnabled(it) }
        }
    }

    /** Ставится первым: отчёт сохраняется, даже если падает сама сборка зависимостей. */
    private fun keepLastCrash() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { AppJournal.crash(error) }
            runCatching { LastCrash.save(this, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Падение сохраняется на устройстве и отправляется при следующем запуске. */
    private fun installCrashReports() {
        val koin = GlobalContext.getOrNull() ?: return
        val reports = runCatching { koin.get<ErrorReportRepository>() }.getOrNull() ?: return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { reports.recordCrash(error) }
            previous?.uncaughtException(thread, error)
        }
        appScope.launch {
            runCatching { if (reports.hasPending()) koin.get<SyncScheduler>().scheduleDiarySync() }
        }
    }
}
