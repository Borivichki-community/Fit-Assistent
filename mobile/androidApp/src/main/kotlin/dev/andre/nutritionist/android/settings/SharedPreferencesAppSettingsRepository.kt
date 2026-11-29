package dev.andre.nutritionist.android.settings

import android.content.Context
import android.content.SharedPreferences
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.settings.AppSettings
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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

    private fun read(): AppSettings = AppSettings(
        activeMealPlanId = preferences.getString(KEY_ACTIVE_PLAN, null)?.let(::MealPlanTemplateId),
    )

    private fun write(settings: AppSettings) {
        preferences.edit()
            .putString(KEY_ACTIVE_PLAN, settings.activeMealPlanId?.raw)
            .commit()
    }

    private companion object {
        const val FILE_NAME = "app_settings"
        const val KEY_ACTIVE_PLAN = "active_meal_plan_id"
    }
}
