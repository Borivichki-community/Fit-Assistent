package dev.andre.nutritionist.android.settings

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import dev.andre.nutritionist.domain.settings.AppLanguage
import java.util.Locale

/** Язык интерфейса приложения: системный механизм с Android 13, замена конфигурации раньше. */
object AppLocale {

    fun tag(language: AppLanguage): String? = when (language) {
        AppLanguage.SYSTEM -> null
        AppLanguage.RUSSIAN -> "ru"
        AppLanguage.ENGLISH -> "en"
    }

    fun wrap(context: Context, language: AppLanguage): Context {
        val tag = tag(language)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || tag == null) return context
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocales(LocaleList(Locale.forLanguageTag(tag)))
        return context.createConfigurationContext(configuration)
    }

    fun apply(activity: Activity, language: AppLanguage) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val tag = tag(language)
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            activity.recreate()
        }
    }
}
