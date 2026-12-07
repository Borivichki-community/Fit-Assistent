package dev.andre.nutritionist.android.health

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlin.coroutines.resume

/**
 * Шаги с аппаратного шагомера телефона: если Health Connect нет или в него никто не пишет шаги. Датчик отдаёт число шагов с последней перезагрузки,
 * поэтому за день считается разница с первым замером этого дня (или с последним замером вчера). Итоги дней хранятся
 * на телефоне: прошлые дни показываются из них.
 */
class PhoneStepCounter(private val context: Context) {
    private val preferences = context.getSharedPreferences("phone_steps", Context.MODE_PRIVATE)
    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

    val isAvailable: Boolean get() = sensor != null

    /** С Android 10 нужно разрешение на физическую активность. */
    fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    /** Разрешение на датчик уже спрашивали: повторно экран о нём не напоминает. */
    fun wasAsked(): Boolean = preferences.getBoolean(ASKED, false)

    fun markAsked() {
        preferences.edit().putBoolean(ASKED, true).apply()
    }

    /** Шаги за [day]: за сегодня - с датчика, за прошлые дни - сохранённый итог. */
    suspend fun steps(day: LocalDate, today: LocalDate): Long {
        if (day != today) return preferences.getLong(totalKey(day), 0L)
        val counter = readCounter() ?: return preferences.getLong(totalKey(day), 0L)
        val baselineKey = baselineKey(day)
        // Начало дня: последний вчерашний замер, иначе первый сегодняшний. Перезагрузка обнуляет датчик.
        val baseline = preferences.getLong(baselineKey, -1L).takeIf { it in 0..counter }
            ?: preferences.getLong(LAST_COUNTER, -1L).takeIf { it in 0..counter && preferences.getString(LAST_DAY, null) != day.toString() }
            // Телефон включали сегодня: датчик считает с нуля, и все его шаги относятся к этому дню.
            ?: 0L.takeIf { bootedToday() }
            ?: counter
        val steps = counter - baseline
        preferences.edit()
            .putLong(baselineKey, baseline)
            .putLong(totalKey(day), maxOf(steps, preferences.getLong(totalKey(day), 0L)))
            .putLong(LAST_COUNTER, counter)
            .putString(LAST_DAY, day.toString())
            .apply()
        return maxOf(steps, preferences.getLong(totalKey(day), 0L))
    }

    private suspend fun readCounter(): Long? {
        val stepSensor = sensor ?: return null
        val manager = sensorManager ?: return null
        if (!hasPermission()) return null
        return withTimeoutOrNull(READ_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        manager.unregisterListener(this)
                        if (continuation.isActive) continuation.resume(event.values.firstOrNull()?.toLong())
                    }

                    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
                }
                manager.registerListener(listener, stepSensor, SensorManager.SENSOR_DELAY_NORMAL)
                continuation.invokeOnCancellation { manager.unregisterListener(listener) }
            }
        }
    }

    private fun bootedToday(): Boolean {
        val now = java.util.Calendar.getInstance()
        val sinceMidnightMs = ((now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE)) * 60 +
            now.get(java.util.Calendar.SECOND)) * 1000L
        return android.os.SystemClock.elapsedRealtime() < sinceMidnightMs
    }

    private fun totalKey(day: LocalDate) = "total_$day"

    private fun baselineKey(day: LocalDate) = "baseline_$day"

    private companion object {
        const val LAST_COUNTER = "last_counter"
        const val LAST_DAY = "last_day"
        const val ASKED = "permission_asked"
        const val READ_TIMEOUT_MS = 3_000L
    }
}
