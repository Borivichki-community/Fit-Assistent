package dev.andre.nutritionist.android.settings

import android.content.Context
import android.content.SharedPreferences
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.settings.AppLanguage
import dev.andre.nutritionist.domain.settings.AppSettings
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import dev.andre.nutritionist.domain.settings.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.settings.SavedVisibility

/** Несекретные настройки устройства; токены авторизации хранятся отдельно в Keystore. */
class SharedPreferencesAppSettingsRepository(
    context: Context,
    private val dispatchers: CoroutineDispatchers,
) : AppSettingsRepository {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private val state = MutableStateFlow(read())

    override val settings: StateFlow<AppSettings> = state.asStateFlow()

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        mutex.withLock {
            val updated = transform(state.value)
            withContext(dispatchers.io) { write(updated) }
            state.value = updated
        }
    }

    private fun read(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            // Раньше хранился один активный план: он становится первым отмеченным.
            shownMealPlanIds = (preferences.getString(KEY_SHOWN_PLANS, null)?.split(PLAN_SEPARATOR)
                ?: listOfNotNull(preferences.getString(KEY_ACTIVE_PLAN, null)))
                .filter { it.isNotBlank() }
                .map(::MealPlanTemplateId),
            themeMode = ThemeMode.entries.firstOrNull { it.name == preferences.getString(KEY_THEME, null) }
                ?: defaults.themeMode,
            language = AppLanguage.entries.firstOrNull { it.name == preferences.getString(KEY_LANGUAGE, null) }
                ?: defaults.language,
            mealReminders = preferences.getStringSet(KEY_REMINDERS, null).orEmpty()
                .mapNotNull { name -> MealType.entries.firstOrNull { it.name == name } }
                .toSet(),
            systemAlertsEnabled = preferences.getBoolean(KEY_ALERTS, defaults.systemAlertsEnabled),
            festiveEffectsEnabled = preferences.getBoolean(KEY_FESTIVE, defaults.festiveEffectsEnabled),
            telemetryEnabled = preferences.getBoolean(KEY_TELEMETRY, defaults.telemetryEnabled),
            telemetryAsked = preferences.getBoolean(KEY_TELEMETRY_ASKED, false),
            acceptedLegal = readPairs(KEY_LEGAL_ACCEPTED),
            ages = readPairs(KEY_AGES),
            pendingLegal = readPairs(KEY_LEGAL_PENDING),
            signUpLegal = preferences.getString(KEY_LEGAL_SIGN_UP, null),
            blockedUsers = preferences.getStringSet(KEY_BLOCKED, null).orEmpty().toSet(),
            exerciseRestSeconds = readPairs(KEY_EXERCISE_REST)
                .mapNotNull { (card, seconds) -> seconds.toIntOrNull()?.let { card to it } }
                .toMap(),
            announcedNotificationKeys = preferences.getStringSet(KEY_ANNOUNCED, null).orEmpty().toSet(),
            notificationPermissionAsked = preferences.getBoolean(KEY_PERMISSION_ASKED, false),
            profileVisibility = preferences.getString(KEY_VISIBILITY_USER, null)?.let { userId ->
                SavedVisibility(
                    userId = UserId(userId),
                    isOpen = preferences.getBoolean(KEY_VISIBILITY_OPEN, true),
                    followersCount = preferences.getLong(KEY_VISIBILITY_FOLLOWERS, 0L),
                    isPending = preferences.getBoolean(KEY_VISIBILITY_PENDING, false),
                )
            },
            inboxSeenAt = preferences.getStringSet(KEY_INBOX_SEEN, null).orEmpty()
                .mapNotNull { entry ->
                    val time = entry.substringAfterLast(SEEN_SEPARATOR).toLongOrNull()
                    time?.let { entry.substringBeforeLast(SEEN_SEPARATOR) to it }
                }
                .toMap(),
        )
    }

    private fun readPairs(key: String): Map<String, String> = preferences.getStringSet(key, null).orEmpty()
        .associate { it.substringBeforeLast(SEEN_SEPARATOR) to it.substringAfterLast(SEEN_SEPARATOR) }

    private fun Map<String, String>.asPairs(): Set<String> =
        map { (key, value) -> "$key$SEEN_SEPARATOR$value" }.toSet()

    private fun write(settings: AppSettings) {
        preferences.edit()
            .putString(KEY_SHOWN_PLANS, settings.shownMealPlanIds.joinToString(PLAN_SEPARATOR) { it.raw })
            .remove(KEY_ACTIVE_PLAN)
            .putString(KEY_THEME, settings.themeMode.name)
            .putString(KEY_LANGUAGE, settings.language.name)
            .putStringSet(KEY_REMINDERS, settings.mealReminders.map { it.name }.toSet())
            .putBoolean(KEY_ALERTS, settings.systemAlertsEnabled)
            .putBoolean(KEY_FESTIVE, settings.festiveEffectsEnabled)
            .putBoolean(KEY_TELEMETRY, settings.telemetryEnabled)
            .putBoolean(KEY_TELEMETRY_ASKED, settings.telemetryAsked)
            .putStringSet(KEY_LEGAL_ACCEPTED, settings.acceptedLegal.asPairs())
            .putStringSet(KEY_AGES, settings.ages.asPairs())
            .putStringSet(KEY_LEGAL_PENDING, settings.pendingLegal.asPairs())
            .putString(KEY_LEGAL_SIGN_UP, settings.signUpLegal)
            .putStringSet(KEY_BLOCKED, settings.blockedUsers)
            .putStringSet(KEY_EXERCISE_REST, settings.exerciseRestSeconds.mapValues { it.value.toString() }.asPairs())
            .putStringSet(KEY_ANNOUNCED, settings.announcedNotificationKeys)
            .putBoolean(KEY_PERMISSION_ASKED, settings.notificationPermissionAsked)
            .putStringSet(
                KEY_INBOX_SEEN,
                settings.inboxSeenAt.map { (userId, time) -> "$userId$SEEN_SEPARATOR$time" }.toSet(),
            )
            .apply {
                val visibility = settings.profileVisibility ?: return@apply
                putString(KEY_VISIBILITY_USER, visibility.userId.raw)
                putBoolean(KEY_VISIBILITY_OPEN, visibility.isOpen)
                putLong(KEY_VISIBILITY_FOLLOWERS, visibility.followersCount)
                putBoolean(KEY_VISIBILITY_PENDING, visibility.isPending)
            }
            .commit()
    }

    companion object {
        const val FILE_NAME = "app_settings"
        const val KEY_ACTIVE_PLAN = "active_meal_plan_id"
        const val KEY_SHOWN_PLANS = "shown_meal_plan_ids"
        const val PLAN_SEPARATOR = ","
        const val KEY_THEME = "theme_mode"
        const val KEY_LANGUAGE = "language"
        const val KEY_REMINDERS = "meal_reminders"
        const val KEY_ALERTS = "system_alerts"
        const val KEY_FESTIVE = "festive_effects"
        const val KEY_TELEMETRY = "telemetry_enabled"
        const val KEY_TELEMETRY_ASKED = "telemetry_asked"
        const val KEY_LEGAL_ACCEPTED = "legal_accepted"
        const val KEY_AGES = "profile_ages"
        const val KEY_LEGAL_PENDING = "legal_pending"
        const val KEY_LEGAL_SIGN_UP = "legal_sign_up"
        const val KEY_BLOCKED = "blocked_users"
        const val KEY_EXERCISE_REST = "exercise_rest_seconds"
        const val KEY_ANNOUNCED = "announced_notifications"
        const val KEY_INBOX_SEEN = "inbox_seen_at"
        const val KEY_PERMISSION_ASKED = "notification_permission_asked"
        const val SEEN_SEPARATOR = '|'
        const val KEY_VISIBILITY_USER = "visibility_user"
        const val KEY_VISIBILITY_OPEN = "visibility_open"
        const val KEY_VISIBILITY_FOLLOWERS = "visibility_followers"
        const val KEY_VISIBILITY_PENDING = "visibility_pending"
    }
}
