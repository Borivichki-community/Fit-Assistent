package dev.andre.nutritionist.android.diagnostics

import android.content.Context
import android.os.Build
import dev.andre.nutritionist.android.BuildConfig
import dev.andre.nutritionist.core.journal.EventJournal
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Журнал приложения на устройстве: пишется в фоне, а при падении, пока процесс не закрылся, сразу. */
object AppJournal {
    private var log: RotatingFileLog? = null // mutable by design: открывается один раз при запуске
    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "app-journal").apply { isDaemon = true }
    }

    fun start(context: Context) {
        log = RotatingFileLog(File(context.filesDir, "journal"))
        EventJournal.connect { line -> write(line) }
        write("app started: ${header()}")
    }

    fun header(): String =
        "version ${BuildConfig.VERSION_NAME}, server ${BuildConfig.DEV_BACKEND_HOST}, " +
            "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}"

    fun write(line: String) {
        val target = log ?: return
        executor.execute { runCatching { target.append(line) } }
    }

    fun crash(error: Throwable) {
        val target = log ?: return
        runCatching { target.append("crash ${error.stackTraceToString()}") }
    }

    /** Файлы журнала после записи всего, что уже поставлено в очередь. */
    fun files(): List<File> {
        runCatching { executor.submit {}.get(2, TimeUnit.SECONDS) }
        return log?.files().orEmpty()
    }
}
