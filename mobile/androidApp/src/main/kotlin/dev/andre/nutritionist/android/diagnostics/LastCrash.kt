package dev.andre.nutritionist.android.diagnostics

import android.content.Context
import android.os.Build

/**
 * Текст последнего падения на этом устройстве. При следующем запуске приложение выключает украшения
 * и показывает отчёт, даже если до сервера он не дошёл или приложение снова упало раньше отправки.
 */
object LastCrash {
    private const val FILE = "last_crash"
    private const val KEY = "report"
    private const val LIMIT = 6_000

    /** Вызывается из обработчика падения, поэтому пишет сразу. */
    fun save(context: Context, error: Throwable) {
        val report = "Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n" +
            error.stackTraceToString()
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY, report.take(LIMIT))
            .commit()
    }

    fun read(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null)

    fun forget(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
