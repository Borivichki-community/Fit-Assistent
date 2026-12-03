package dev.andre.nutritionist.presentation.settings

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.DefaultRegions
import dev.andre.nutritionist.domain.model.ReportPeriod
import dev.andre.nutritionist.domain.settings.AppLanguage
import dev.andre.nutritionist.domain.settings.ThemeMode
import dev.andre.nutritionist.presentation.formatters.CountFormatter

class SettingsUiStateMapper : UiStateMapper<SettingsState, SettingsUiState> {

    override fun map(state: SettingsState): SettingsUiState = SettingsUiState(
        isBusy = state.isBusy,
        dialog = state.dialog?.let { dialog(state, it) },
        content = when (state.content) {
            SettingsState.Content.Loading -> SettingsUiState.Content.Loading
            SettingsState.Content.Ready -> SettingsUiState.Content.Ready(
                displayName = state.displayName?.takeIf { it.isNotBlank() } ?: "Пользователь",
                email = state.email?.takeIf { it.isNotBlank() },
                username = (state.visibility as? VisibilityState.Loaded)?.profile?.username
                    ?.let { "@$it" }.orEmpty(),
                visibility = when (val visibility = state.visibility) {
                    VisibilityState.Loading -> VisibilityUiModel.Loading
                    VisibilityState.Unavailable -> VisibilityUiModel.Unavailable
                    is VisibilityState.Loaded -> VisibilityUiModel.Loaded(
                        isOpen = visibility.profile.isOpen,
                        followersLabel = listOfNotNull(
                            CountFormatter.followers(visibility.profile.followersCount),
                            "отправится при появлении сети".takeIf { visibility.profile.isPending },
                        ).joinToString(" · "),
                    )
                },
                regionLabel = DefaultRegions.resolveName(state.profile?.regionId, state.regions),
                unitsLabel = UNITS_LABEL,
                languageLabel = languageLabel(state.settings.language),
                themeLabel = themeLabel(state.settings.themeMode),
                festiveEffects = state.settings.festiveEffectsEnabled,
                telemetry = state.settings.telemetryEnabled,
            )
        },
    )

    private fun dialog(state: SettingsState, dialog: SettingsDialog): SettingsDialogUiModel = when (dialog) {
        SettingsDialog.REGION -> SettingsDialogUiModel.RegionChoice(state.profile?.regionId, state.regions)
        SettingsDialog.UNITS -> SettingsDialogUiModel.Units(UNITS_LABEL)
        SettingsDialog.LANGUAGE -> SettingsDialogUiModel.Language(
            AppLanguage.entries.map {
                SettingsOptionUiModel(it, languageLabel(it), it == state.settings.language)
            },
        )
        SettingsDialog.THEME -> SettingsDialogUiModel.Theme(
            ThemeMode.entries.map { SettingsOptionUiModel(it, themeLabel(it), it == state.settings.themeMode) },
        )
        SettingsDialog.EXPORT -> SettingsDialogUiModel.Export(
            ReportPeriod.entries.map { SettingsOptionUiModel(it, periodLabel(it), isSelected = false) },
        )
        SettingsDialog.CLEAR_CACHE -> SettingsDialogUiModel.ClearCache
        SettingsDialog.DELETE_ACCOUNT -> SettingsDialogUiModel.DeleteAccount
    }

    private fun periodLabel(period: ReportPeriod): String = when (period) {
        ReportPeriod.WEEK -> "Последние 7 дней"
        ReportPeriod.MONTH -> "Последние 30 дней"
        ReportPeriod.ALL_TIME -> "Всё время"
    }

    private fun languageLabel(language: AppLanguage): String = when (language) {
        AppLanguage.SYSTEM -> "Как в системе"
        AppLanguage.RUSSIAN -> "Русский"
        AppLanguage.ENGLISH -> "English"
    }

    private fun themeLabel(mode: ThemeMode): String = when (mode) {
        ThemeMode.SYSTEM -> "Как в системе"
        ThemeMode.LIGHT -> "Светлая"
        ThemeMode.DARK -> "Тёмная"
    }

    private companion object {
        /** Единственный набор единиц, который сейчас поддерживает приложение. */
        const val UNITS_LABEL = "Метрические: г, кг, ккал, ₽"
    }
}
