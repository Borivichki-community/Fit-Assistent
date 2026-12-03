package dev.andre.nutritionist.presentation.settings

import dev.andre.nutritionist.core.kotea.DslUpdate

class SettingsUpdate : DslUpdate<SettingsState, SettingsEvent, SettingsCommand, SettingsNews>() {

    override fun NextBuilder<SettingsState, SettingsCommand, SettingsNews>.update(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.Ui -> onUi(event)
            is SettingsEvent.Internal -> onInternal(event)
        }
    }

    private fun NextBuilder<SettingsState, SettingsCommand, SettingsNews>.onUi(event: SettingsEvent.Ui) {
        when (event) {
            is SettingsEvent.Ui.Load -> {
                state { copy(userId = event.userId, displayName = event.displayName, email = event.email) }
                commands(
                    SettingsCommand.Load(event.userId),
                    SettingsCommand.SyncPublicProfile(event.displayName),
                )
            }

            is SettingsEvent.Ui.ProfileOpenChanged -> {
                val current = state.visibility as? VisibilityState.Loaded ?: return
                if (state.isBusy || current.profile.isOpen == event.isOpen) return
                state { copy(isBusy = true) }
                commands(SettingsCommand.SetProfileOpen(event.isOpen))
            }

            SettingsEvent.Ui.RetryVisibility -> {
                state { copy(visibility = VisibilityState.Loading) }
                commands(SettingsCommand.SyncPublicProfile(state.displayName))
            }

            is SettingsEvent.Ui.DialogRequested -> {
                // Регион хранится в профиле, без анкеты менять нечего.
                if (event.dialog == SettingsDialog.REGION && state.profile == null) {
                    news(SettingsNews.ShowMessage("Сначала заполните анкету профиля"))
                    return
                }
                state { copy(dialog = event.dialog) }
            }

            SettingsEvent.Ui.DialogDismissed -> state { copy(dialog = null) }

            is SettingsEvent.Ui.RegionSelected -> {
                val profile = state.profile ?: return
                if (state.isBusy) return
                state { copy(dialog = null) }
                if (profile.regionId == event.regionId) return
                state { copy(isBusy = true) }
                commands(SettingsCommand.SetRegion(profile, event.regionId))
            }

            is SettingsEvent.Ui.LanguageSelected -> {
                state { copy(dialog = null) }
                if (state.settings.language != event.language) {
                    commands(SettingsCommand.SetLanguage(event.language))
                }
            }

            is SettingsEvent.Ui.ThemeSelected -> {
                state { copy(dialog = null) }
                commands(SettingsCommand.SetTheme(event.mode))
            }

            is SettingsEvent.Ui.FestiveEffectsToggled ->
                commands(SettingsCommand.SetFestiveEffects(event.enabled))

            is SettingsEvent.Ui.TelemetryToggled ->
                commands(SettingsCommand.SetTelemetry(event.enabled))

            is SettingsEvent.Ui.ExportPeriodSelected -> {
                if (state.isBusy) return
                state { copy(dialog = null, isBusy = true) }
                commands(SettingsCommand.Export(state.userId, event.period, state.displayName))
            }

            SettingsEvent.Ui.ShareJournalClicked -> news(SettingsNews.ShareJournal)

            is SettingsEvent.Ui.ExportFinished -> news(
                SettingsNews.ShowMessage(if (event.saved) "Файл сохранён" else "Файл не сохранён"),
            )

            SettingsEvent.Ui.DeleteAccountConfirmed -> {
                if (state.isBusy) return
                state { copy(dialog = null, isBusy = true) }
                commands(SettingsCommand.DeleteAccount(state.userId))
            }

            SettingsEvent.Ui.ClearCacheConfirmed -> {
                if (state.isBusy) return
                state { copy(dialog = null, isBusy = true) }
                commands(SettingsCommand.ClearCache(state.userId))
            }
        }
    }

    private fun NextBuilder<SettingsState, SettingsCommand, SettingsNews>.onInternal(event: SettingsEvent.Internal) {
        when (event) {
            is SettingsEvent.Internal.Loaded -> state {
                copy(
                    profile = event.profile,
                    regions = event.regions,
                    settings = event.settings,
                    content = SettingsState.Content.Ready,
                )
            }

            is SettingsEvent.Internal.VisibilityLoaded -> {
                val previous = (state.visibility as? VisibilityState.Loaded)?.profile
                state { copy(visibility = VisibilityState.Loaded(event.profile), isBusy = false) }
                if (previous != null && previous.isOpen != event.profile.isOpen) {
                    news(
                        SettingsNews.ShowMessage(
                            when {
                                event.profile.isPending ->
                                    "Нет связи: изменение отправится позже, пока профиль виден по-прежнему"
                                event.profile.isOpen -> "Профиль открыт"
                                else -> "Профиль закрыт для подписок и копирования"
                            },
                        ),
                    )
                }
            }

            is SettingsEvent.Internal.VisibilityFailed -> {
                state {
                    copy(
                        visibility = if (event.wasChange) visibility else VisibilityState.Unavailable,
                        isBusy = if (event.wasChange) false else isBusy,
                    )
                }
                if (event.wasChange) news(SettingsNews.ShowMessage("Не удалось изменить видимость профиля"))
            }

            is SettingsEvent.Internal.SettingsChanged -> {
                val languageChanged = state.settings.language != event.settings.language
                state { copy(settings = event.settings) }
                if (languageChanged) news(SettingsNews.ApplyLanguage(event.settings.language))
            }

            is SettingsEvent.Internal.RegionSaved -> {
                state { copy(profile = event.profile, isBusy = false) }
                news(SettingsNews.ShowMessage("Регион цен сохранён"))
            }

            SettingsEvent.Internal.RegionFailed -> {
                state { copy(isBusy = false) }
                news(SettingsNews.ShowMessage("Не удалось сохранить регион. Проверьте подключение"))
            }

            is SettingsEvent.Internal.ExportReady -> {
                state { copy(isBusy = false) }
                news(SettingsNews.SaveExportFile(event.document))
            }

            SettingsEvent.Internal.ExportEmpty -> {
                state { copy(isBusy = false) }
                news(SettingsNews.ShowMessage("За этот срок в дневнике нет записей"))
            }

            SettingsEvent.Internal.ExportFailed -> {
                state { copy(isBusy = false) }
                news(SettingsNews.ShowMessage("Не удалось подготовить отчёт"))
            }

            is SettingsEvent.Internal.AccountDeletionSent -> {
                state { copy(isBusy = false) }
                if (event.isSent) {
                    news(SettingsNews.AccountDeletionAccepted)
                } else {
                    news(SettingsNews.ShowMessage("Нет связи: запрос на удаление не отправлен. Повторите, когда появится интернет"))
                }
            }

            is SettingsEvent.Internal.CacheCleared -> {
                state { copy(isBusy = false) }
                news(
                    SettingsNews.ShowMessage(
                        if (event.success) "Локальный кэш очищен" else "Не удалось очистить кэш",
                    ),
                )
            }
        }
    }
}
