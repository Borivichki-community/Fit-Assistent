package dev.andre.nutritionist.android.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dev.andre.nutritionist.domain.activity.ActivitySource
import dev.andre.nutritionist.domain.activity.DayActivity
import dev.andre.nutritionist.domain.activity.HealthActivityGateway
import dev.andre.nutritionist.domain.activity.HealthAvailability
import dev.andre.nutritionist.domain.activity.HealthWorkout
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.DateTimeUnit
import java.time.Duration
import kotlin.math.roundToInt

/** Читает шаги, активные калории и тренировки из Health Connect; сюда же пишут Google Fit и Samsung Health. */
class AndroidHealthConnectGateway(
    private val context: Context,
    private val dispatchers: CoroutineDispatchers,
    private val phoneSteps: PhoneStepCounter = PhoneStepCounter(context),
) : HealthActivityGateway {

    /** Health Connect на телефоне нет или его надо ставить: тогда шаги считает датчик телефона. */
    private fun isHealthConnectMissing(): Boolean = HealthConnectClient.getSdkStatus(context) != HealthConnectClient.SDK_AVAILABLE

    override suspend fun availability(): HealthAvailability = withContext(dispatchers.io) {
        if (isHealthConnectMissing() && phoneSteps.isAvailable) {
            return@withContext if (phoneSteps.hasPermission()) HealthAvailability.READY else HealthAvailability.NEEDS_SENSOR_PERMISSION
        }
        when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> {
                val granted = runCatching { client().permissionController.getGrantedPermissions() }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrDefault(emptySet())
                when {
                    !granted.containsAll(PERMISSIONS) -> HealthAvailability.NEEDS_PERMISSION
                    // Samsung Health и шагомеры часто не пишут шаги в Health Connect: датчик телефона их досчитает.
                    phoneSteps.isAvailable && !phoneSteps.hasPermission() && !phoneSteps.wasAsked() ->
                        HealthAvailability.NEEDS_SENSOR_PERMISSION
                    else -> HealthAvailability.READY
                }
            }
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthAvailability.NEEDS_INSTALL
            else -> HealthAvailability.NOT_SUPPORTED
        }
    }

    override suspend fun readDay(day: LocalDate): Result<DayActivity> = withContext(dispatchers.io) {
        if (isHealthConnectMissing() && phoneSteps.isAvailable) {
            return@withContext runCatching {
                val today = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
                DayActivity(phoneSteps.steps(day, today), 0, emptyList(), ActivitySource.PHONE_SENSOR)
            }.onFailure { if (it is CancellationException) throw it }
        }
        runCatching {
            val zone = TimeZone.currentSystemDefault()
            val range = TimeRangeFilter.between(
                day.atStartOfDayIn(zone).toJavaInstant(),
                day.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toJavaInstant(),
            )
            val health = client()
            val totals = health.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                    timeRangeFilter = range,
                ),
            )
            val sessions = health.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, range)).records
            val healthSteps = totals[StepsRecord.COUNT_TOTAL] ?: 0L
            val today = kotlin.time.Clock.System.now().toLocalDateTime(zone).date
            val sensorSteps = if (phoneSteps.isAvailable && phoneSteps.hasPermission()) phoneSteps.steps(day, today) else 0L
            val activeCalories = totals[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories?.roundToInt() ?: 0
            // В Health Connect ничего нет, а датчик насчитал шаги: показываем его как источник.
            val onlySensor = healthSteps == 0L && activeCalories == 0 && sessions.isEmpty() && sensorSteps > 0L
            DayActivity(
                steps = maxOf(healthSteps, sensorSteps),
                source = if (onlySensor) ActivitySource.PHONE_SENSOR else ActivitySource.HEALTH_CONNECT,
                activeCalories = activeCalories,
                workouts = sessions.map { session ->
                    val burned = health.aggregate(
                        AggregateRequest(
                            metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                            timeRangeFilter = TimeRangeFilter.between(session.startTime, session.endTime),
                        ),
                    )[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories?.roundToInt() ?: 0
                    HealthWorkout(
                        title = session.title?.takeIf { it.isNotBlank() } ?: WorkoutTitles.of(session.exerciseType),
                        minutes = Duration.between(session.startTime, session.endTime).toMinutes().toInt(),
                        caloriesBurned = burned,
                    )
                },
            )
        }.onFailure { if (it is CancellationException) throw it }
    }

    private fun client(): HealthConnectClient = HealthConnectClient.getOrCreate(context)

    private fun kotlin.time.Instant.toJavaInstant(): java.time.Instant =
        java.time.Instant.ofEpochMilli(toEpochMilliseconds())

    companion object {
        /** Те же права записаны в манифесте: без этого системный запрос не покажется. */
        val PERMISSIONS: Set<String> = setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        )
    }
}
