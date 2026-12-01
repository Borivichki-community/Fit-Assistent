package dev.andre.nutritionist.android

import dev.andre.nutritionist.android.work.NotificationsWorker
import android.app.Application
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.diagnostics.AppJournal
import dev.andre.nutritionist.android.diagnostics.LastCrash
import dev.andre.nutritionist.android.di.androidAppModule
import dev.andre.nutritionist.di.initKoin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import dev.andre.nutritionist.domain.repository.ErrorReportRepository
import dev.andre.nutritionist.domain.sync.SyncScheduler

class NutritionistApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        AppJournal.start(this)
        keepLastCrash()
        if (GlobalContext.getOrNull() == null) {
            initKoin {
                androidContext(this@NutritionistApp)
                modules(androidAppModule)
            }
        }
        // Фоновый прогрев EncryptedSharedPreferences / Android Keystore до обращения в MainActivity
        appScope.launch {
            runCatching { GlobalContext.getOrNull()?.get<AuthRepository>()?.isAuthenticated() }
        }
        installCrashReports()
        // WorkManager недоступен в части unit-тестов, а запуск приложения от него не зависит.
        runCatching { NotificationsWorker.schedule(this) }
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
