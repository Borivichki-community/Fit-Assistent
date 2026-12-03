package dev.andre.nutritionist.presentation.settings

import dev.andre.nutritionist.domain.model.Region
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.ReportPeriod
import dev.andre.nutritionist.domain.settings.AppLanguage
import dev.andre.nutritionist.domain.settings.ThemeMode

data class SettingsOptionUiModel<T>(
    val value: T,
    val label: String,
    val isSelected: Boolean,
)

sealed interface SettingsDialogUiModel {
    data class RegionChoice(val selectedId: RegionId?, val regions: List<Region>) : SettingsDialogUiModel
    data class Units(val label: String) : SettingsDialogUiModel
    data class Language(val options: List<SettingsOptionUiModel<AppLanguage>>) : SettingsDialogUiModel
    data class Theme(val options: List<SettingsOptionUiModel<ThemeMode>>) : SettingsDialogUiModel
    data class Export(val options: List<SettingsOptionUiModel<ReportPeriod>>) : SettingsDialogUiModel
    data object ClearCache : SettingsDialogUiModel
    data object DeleteAccount : SettingsDialogUiModel
}

sealed interface VisibilityUiModel {
    data object Loading : VisibilityUiModel
    data class Loaded(val isOpen: Boolean, val followersLabel: String) : VisibilityUiModel
    data object Unavailable : VisibilityUiModel
}

data class SettingsUiState(
    val isBusy: Boolean = false,
    val dialog: SettingsDialogUiModel? = null,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data class Ready(
            val displayName: String,
            val email: String?,
            /** Пустая строка — имени нет (вход по адресу) или оно неизвестно без связи. */
            val username: String = "",
            val visibility: VisibilityUiModel,
            val regionLabel: String,
            val unitsLabel: String,
            val languageLabel: String,
            val themeLabel: String,
            val festiveEffects: Boolean = true,
            val telemetry: Boolean = true,
        ) : Content
    }
}
