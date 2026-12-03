package dev.andre.nutritionist.presentation.settings

import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.Region
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.ReportPeriod
import dev.andre.nutritionist.presentation.export.DiaryReportDocument
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.settings.AppLanguage
import dev.andre.nutritionist.domain.settings.AppSettings
import dev.andre.nutritionist.domain.settings.ThemeMode

enum class SettingsDialog { REGION, UNITS, LANGUAGE, THEME, EXPORT, CLEAR_CACHE, DELETE_ACCOUNT }

/** Видимость профиля хранится на сервере и может быть временно недоступна. */
sealed interface VisibilityState {
    data object Loading : VisibilityState
    data class Loaded(val profile: PublicProfile) : VisibilityState
    data object Unavailable : VisibilityState
}

data class SettingsState(
    val userId: UserId = UserId(""),
    val displayName: String? = null,
    val email: String? = null,
    val settings: AppSettings = AppSettings(),
    val profile: Profile? = null,
    val regions: List<Region> = emptyList(),
    val visibility: VisibilityState = VisibilityState.Loading,
    val dialog: SettingsDialog? = null,
    val isBusy: Boolean = false,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data object Ready : Content
    }
}

sealed interface SettingsEvent {
    sealed interface Ui : SettingsEvent {
        data class Load(val userId: UserId, val displayName: String?, val email: String?) : Ui
        data class ProfileOpenChanged(val isOpen: Boolean) : Ui
        data object RetryVisibility : Ui
        data class DialogRequested(val dialog: SettingsDialog) : Ui
        data object DialogDismissed : Ui
        /** null означает среднюю цену по всем регионам. */
        data class RegionSelected(val regionId: RegionId?) : Ui
        data class LanguageSelected(val language: AppLanguage) : Ui
        data class ThemeSelected(val mode: ThemeMode) : Ui
        data class FestiveEffectsToggled(val enabled: Boolean) : Ui
        data class TelemetryToggled(val enabled: Boolean) : Ui
        data class ExportPeriodSelected(val period: ReportPeriod) : Ui
        data class ExportFinished(val saved: Boolean) : Ui
        data object ShareJournalClicked : Ui
        data object ClearCacheConfirmed : Ui
        data object DeleteAccountConfirmed : Ui
    }

    sealed interface Internal : SettingsEvent {
        data class Loaded(val profile: Profile?, val regions: List<Region>, val settings: AppSettings) : Internal
        data class VisibilityLoaded(val profile: PublicProfile) : Internal
        data class VisibilityFailed(val wasChange: Boolean) : Internal
        data class SettingsChanged(val settings: AppSettings) : Internal
        data class RegionSaved(val profile: Profile) : Internal
        data object RegionFailed : Internal
        data class ExportReady(val document: DiaryReportDocument) : Internal
        data object ExportEmpty : Internal
        data object ExportFailed : Internal
        data class CacheCleared(val success: Boolean) : Internal
        data class AccountDeletionSent(val isSent: Boolean) : Internal
    }
}

sealed interface SettingsCommand {
    data class Load(val userId: UserId) : SettingsCommand
    data class SyncPublicProfile(val displayName: String?) : SettingsCommand
    data class SetProfileOpen(val isOpen: Boolean) : SettingsCommand
    data class SetRegion(val profile: Profile, val regionId: RegionId?) : SettingsCommand
    data class SetLanguage(val language: AppLanguage) : SettingsCommand
    data class SetTheme(val mode: ThemeMode) : SettingsCommand
    data class SetFestiveEffects(val enabled: Boolean) : SettingsCommand
    data class SetTelemetry(val enabled: Boolean) : SettingsCommand
    data class Export(val userId: UserId, val period: ReportPeriod, val userName: String?) : SettingsCommand
    data class ClearCache(val userId: UserId) : SettingsCommand
    data class DeleteAccount(val userId: UserId) : SettingsCommand
}

sealed interface SettingsNews {
    data class ShowMessage(val message: String) : SettingsNews
    data class SaveExportFile(val document: DiaryReportDocument) : SettingsNews
    data class ApplyLanguage(val language: AppLanguage) : SettingsNews
    data object ShareJournal : SettingsNews
    /** Запрос на удаление принят сервером: приложение выходит из аккаунта. */
    data object AccountDeletionAccepted : SettingsNews
}
