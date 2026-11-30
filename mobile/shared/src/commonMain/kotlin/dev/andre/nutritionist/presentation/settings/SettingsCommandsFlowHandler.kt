package dev.andre.nutritionist.presentation.settings

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.model.DefaultRegions
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.LocalCacheRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.domain.settings.AppSettings
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import dev.andre.nutritionist.domain.usecase.BuildDiaryReportUseCase
import dev.andre.nutritionist.presentation.export.DiaryReportFormatter
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SettingsCommandsFlowHandler(
    private val settingsRepository: AppSettingsRepository,
    private val profileRepository: ProfileRepository,
    private val catalogRepository: CatalogRepository,
    private val socialRepository: SocialRepository,
    private val localCacheRepository: LocalCacheRepository,
    private val buildDiaryReport: BuildDiaryReportUseCase,
    private val formatter: DiaryReportFormatter = DiaryReportFormatter(),
) : CommandsFlowHandler<SettingsCommand, SettingsEvent> {

    override fun handle(commands: Flow<SettingsCommand>): Flow<SettingsEvent> = channelFlow {
        // Каждая команда выполняется независимо: медленный сервер не блокирует тему и язык.
        commands.collect { command -> launch { send(execute(command)) } }
    }

    private suspend fun execute(command: SettingsCommand): SettingsEvent = when (command) {
        is SettingsCommand.Load -> {
            // Без профиля настройки приложения всё равно должны открыться.
            val profile = runCatching {
                profileRepository.observeProfile(command.userId).first()
                    ?: profileRepository.getProfile(command.userId)
            }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            val regions = catalogRepository.listRegions()
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?: DefaultRegions.ALL
            SettingsEvent.Internal.Loaded(profile, regions, settingsRepository.settings.value)
        }

        // Заодно сообщаем серверу имя, под которым пользователя увидят в поиске.
        is SettingsCommand.SyncPublicProfile ->
            socialRepository.updateMyPublicProfile(displayName = command.displayName).fold(
                onSuccess = { SettingsEvent.Internal.VisibilityLoaded(it) },
                onFailure = { SettingsEvent.Internal.VisibilityFailed(wasChange = false) },
            )

        is SettingsCommand.SetProfileOpen ->
            socialRepository.updateMyPublicProfile(isOpen = command.isOpen).fold(
                onSuccess = { SettingsEvent.Internal.VisibilityLoaded(it) },
                onFailure = { SettingsEvent.Internal.VisibilityFailed(wasChange = true) },
            )

        is SettingsCommand.SetRegion ->
            profileRepository.updateProfile(command.profile.copy(regionId = command.regionId)).fold(
                onSuccess = { SettingsEvent.Internal.RegionSaved(it) },
                onFailure = {
                    if (it is CancellationException) throw it
                    SettingsEvent.Internal.RegionFailed
                },
            )

        is SettingsCommand.SetLanguage -> save { it.copy(language = command.language) }

        is SettingsCommand.SetTheme -> save { it.copy(themeMode = command.mode) }

        is SettingsCommand.Export -> buildDiaryReport(command.userId, command.period).fold(
            onSuccess = { report ->
                if (report == null) {
                    SettingsEvent.Internal.ExportEmpty
                } else {
                    SettingsEvent.Internal.ExportReady(formatter.format(report, command.userName))
                }
            },
            onFailure = { SettingsEvent.Internal.ExportFailed },
        )

        is SettingsCommand.SetUsername -> socialRepository.setUsername(command.username).fold(
            onSuccess = { SettingsEvent.Internal.UsernameSaved(it) },
            onFailure = {
                if (it is CancellationException) throw it
                SettingsEvent.Internal.UsernameFailed(
                    ErrorMessageFormatter.format(it, "Не удалось сохранить имя. Проверьте подключение"),
                )
            },
        )

        is SettingsCommand.ClearCache ->
            SettingsEvent.Internal.CacheCleared(localCacheRepository.clear(command.userId).isSuccess)
    }

    private suspend fun save(transform: (AppSettings) -> AppSettings): SettingsEvent {
        settingsRepository.update(transform)
        return SettingsEvent.Internal.SettingsChanged(settingsRepository.settings.value)
    }
}
