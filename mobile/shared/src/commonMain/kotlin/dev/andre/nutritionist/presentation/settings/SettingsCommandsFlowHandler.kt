package dev.andre.nutritionist.presentation.settings

import dev.andre.nutritionist.domain.repository.ErrorReportRepository
import dev.andre.nutritionist.domain.model.UserId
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SettingsCommandsFlowHandler(
    private val settingsRepository: AppSettingsRepository,
    private val profileRepository: ProfileRepository,
    private val catalogRepository: CatalogRepository,
    private val socialRepository: SocialRepository,
    private val localCacheRepository: LocalCacheRepository,
    private val buildDiaryReport: BuildDiaryReportUseCase,
    private val formatter: DiaryReportFormatter = DiaryReportFormatter(),
    private val errorReports: ErrorReportRepository? = null,
) : CommandsFlowHandler<SettingsCommand, SettingsEvent> {

    override fun handle(commands: Flow<SettingsCommand>): Flow<SettingsEvent> = channelFlow {
        // Каждая команда выполняется независимо: медленный сервер не блокирует тему и язык.
        commands.collect { command -> launch { send(execute(command)) } }
    }

    private suspend fun execute(command: SettingsCommand): SettingsEvent = when (command) {
        is SettingsCommand.Load -> {
            // Без профиля настройки приложения всё равно должны открыться.
            // Медленный сервер не задерживает экран: профиль и список регионов ждут недолго.
            val profile = runCatching {
                profileRepository.observeProfile(command.userId).first()
                    ?: withTimeoutOrNull(SERVER_WAIT_MILLIS) { profileRepository.getProfile(command.userId) }
            }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            val regions = withTimeoutOrNull(SERVER_WAIT_MILLIS) { catalogRepository.listRegions() }
                ?.onFailure { if (it is CancellationException) throw it }
                ?.getOrNull()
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

        is SettingsCommand.SetFestiveEffects -> save { it.copy(festiveEffectsEnabled = command.enabled) }

        is SettingsCommand.SetTelemetry -> save { it.copy(telemetryEnabled = command.enabled, telemetryAsked = true) }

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

        is SettingsCommand.DeleteAccount -> SettingsEvent.Internal.AccountDeletionSent(requestDeletion(command.userId))

        is SettingsCommand.ClearCache ->
            SettingsEvent.Internal.CacheCleared(localCacheRepository.clear(command.userId).isSuccess)
    }

    /** Запрос уходит на сервер вместе с обращениями пользователя; без связи он не считается принятым. */
    private suspend fun requestDeletion(userId: UserId): Boolean {
        val reports = errorReports ?: return false
        val sent = reports.reportProblem("$ACCOUNT_DELETION_SUBJECT ${userId.raw}", "Пользователь просит удалить аккаунт и все данные")
        sent.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        if (sent.isFailure) return false
        withTimeoutOrNull(SEND_WAIT_MILLIS) { reports.sendPending() }
        if (reports.hasPending()) return false
        localCacheRepository.clear(userId)
        return true
    }

    private suspend fun save(transform: (AppSettings) -> AppSettings): SettingsEvent {
        settingsRepository.update(transform)
        return SettingsEvent.Internal.SettingsChanged(settingsRepository.settings.value)
    }

    private companion object {
        /** Сколько экран настроек ждёт сервер, прежде чем показаться с тем, что есть на устройстве. */
        const val SERVER_WAIT_MILLIS = 2_000L
        const val SEND_WAIT_MILLIS = 15_000L
        const val ACCOUNT_DELETION_SUBJECT = "account-deletion"
    }
}
