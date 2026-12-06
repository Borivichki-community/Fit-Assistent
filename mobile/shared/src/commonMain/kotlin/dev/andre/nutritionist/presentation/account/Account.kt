package dev.andre.nutritionist.presentation.account

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.repository.AccountInfo
import dev.andre.nutritionist.domain.repository.AccountRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.presentation.formatters.CountFormatter
import dev.andre.nutritionist.presentation.settings.VisibilityState
import dev.andre.nutritionist.presentation.settings.VisibilityUiModel
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

private const val MAX_NAME = 60

data class AccountState(
    val firstName: String = "",
    val lastName: String = "",
    val isSaving: Boolean = false,
    /** Сохранить не вышло: следующий уход не удерживает пользователя на экране. */
    val saveFailed: Boolean = false,
    /** Открытость профиля для других людей и число подписчиков. */
    val visibility: VisibilityState = VisibilityState.Loading,
    val isVisibilityBusy: Boolean = false,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data class Ready(val saved: AccountInfo) : Content
        data class Error(val message: String) : Content
    }
}

sealed interface AccountEvent {
    sealed interface Ui : AccountEvent {
        data object Opened : Ui
        data class FirstNameChanged(val value: String) : Ui
        data class LastNameChanged(val value: String) : Ui
        /** Кнопки «сохранить» нет: изменённое имя сохраняется при уходе с экрана. */
        data object BackRequested : Ui
        data class ProfileOpenChanged(val isOpen: Boolean) : Ui
        data object RetryVisibility : Ui
    }

    sealed interface Internal : AccountEvent {
        data class Loaded(val account: AccountInfo) : Internal
        data class LoadFailed(val error: Throwable) : Internal
        data class Saved(val account: AccountInfo) : Internal
        data class SaveFailed(val error: Throwable) : Internal
        data class VisibilityLoaded(val profile: PublicProfile) : Internal
        data class VisibilityFailed(val wasChange: Boolean) : Internal
    }
}

sealed interface AccountCommand {
    data object Load : AccountCommand
    data class Rename(val firstName: String, val lastName: String) : AccountCommand
    data class SyncVisibility(val displayName: String?) : AccountCommand
    data class SetProfileOpen(val isOpen: Boolean) : AccountCommand
}

sealed interface AccountNews {
    data object Leave : AccountNews
    data class ShowMessage(val message: String) : AccountNews
}

class AccountUpdate : DslUpdate<AccountState, AccountEvent, AccountCommand, AccountNews>() {

    override fun NextBuilder<AccountState, AccountCommand, AccountNews>.update(event: AccountEvent) {
        val ready = state.content as? AccountState.Content.Ready
        when (event) {
            AccountEvent.Ui.Opened -> commands(AccountCommand.Load)
            is AccountEvent.Ui.FirstNameChanged -> if (ready != null && !state.isSaving) {
                state { copy(firstName = event.value.take(MAX_NAME), saveFailed = false) }
            }
            is AccountEvent.Ui.LastNameChanged -> if (ready != null && !state.isSaving) {
                state { copy(lastName = event.value.take(MAX_NAME), saveFailed = false) }
            }
            AccountEvent.Ui.BackRequested -> {
                if (state.isSaving) return
                if (ready == null || state.saveFailed || !isChanged(ready.saved)) {
                    news(AccountNews.Leave)
                    return
                }
                if (state.firstName.isBlank()) {
                    state { copy(saveFailed = true) }
                    news(AccountNews.ShowMessage("Имя не может быть пустым. Нажмите «Назад» ещё раз, чтобы выйти без изменения"))
                    return
                }
                state { copy(isSaving = true) }
                commands(AccountCommand.Rename(state.firstName.trim(), state.lastName.trim()))
            }
            is AccountEvent.Ui.ProfileOpenChanged -> {
                val current = state.visibility as? VisibilityState.Loaded ?: return
                if (state.isVisibilityBusy || current.profile.isOpen == event.isOpen) return
                state { copy(isVisibilityBusy = true) }
                commands(AccountCommand.SetProfileOpen(event.isOpen))
            }
            AccountEvent.Ui.RetryVisibility -> {
                state { copy(visibility = VisibilityState.Loading) }
                commands(AccountCommand.SyncVisibility(ready?.saved?.fullName))
            }
            is AccountEvent.Internal.VisibilityLoaded ->
                state { copy(visibility = VisibilityState.Loaded(event.profile), isVisibilityBusy = false) }
            is AccountEvent.Internal.VisibilityFailed -> {
                state {
                    copy(
                        visibility = if (event.wasChange) visibility else VisibilityState.Unavailable,
                        isVisibilityBusy = false,
                    )
                }
                if (event.wasChange) news(AccountNews.ShowMessage("Не удалось изменить видимость профиля. Проверьте связь"))
            }
            is AccountEvent.Internal.Loaded -> {
                // Свежий ответ не стирает то, что человек уже начал набирать.
                val untouched = ready == null || !isChanged(ready.saved)
                state {
                    copy(
                        firstName = if (untouched) event.account.firstName else firstName,
                        lastName = if (untouched) event.account.lastName else lastName,
                        content = AccountState.Content.Ready(event.account),
                    )
                }
                if (ready == null) commands(AccountCommand.SyncVisibility(event.account.fullName.takeIf { it.isNotBlank() }))
            }
            is AccountEvent.Internal.LoadFailed -> if (ready == null) {
                state { copy(content = AccountState.Content.Error(ErrorMessageFormatter.format(event.error, "Не удалось загрузить данные"))) }
            }
            is AccountEvent.Internal.Saved -> {
                state { copy(isSaving = false, content = AccountState.Content.Ready(event.account)) }
                news(AccountNews.Leave)
            }
            is AccountEvent.Internal.SaveFailed -> {
                state { copy(isSaving = false, saveFailed = true) }
                val reason = ErrorMessageFormatter.format(event.error, "Не удалось сохранить имя")
                news(AccountNews.ShowMessage("$reason. Нажмите «Назад» ещё раз, чтобы выйти без изменения"))
            }
        }
    }

    private fun NextBuilder<AccountState, AccountCommand, AccountNews>.isChanged(saved: AccountInfo): Boolean =
        state.firstName.trim() != saved.firstName || state.lastName.trim() != saved.lastName
}

class AccountCommandsFlowHandler(
    private val accounts: AccountRepository,
    private val social: SocialRepository,
) : CommandsFlowHandler<AccountCommand, AccountEvent> {

    override fun handle(commands: Flow<AccountCommand>): Flow<AccountEvent> = flow {
        commands.collect { command ->
            when (command) {
                AccountCommand.Load -> {
                    // Сначала то, что известно по входу: экран не ждёт сервер.
                    accounts.saved()?.let { emit(AccountEvent.Internal.Loaded(it)) }
                    accounts.load().fold(
                        onSuccess = { emit(AccountEvent.Internal.Loaded(it)) },
                        onFailure = {
                            if (it is CancellationException) throw it
                            emit(AccountEvent.Internal.LoadFailed(it))
                        },
                    )
                }
                is AccountCommand.SyncVisibility ->
                    social.updateMyPublicProfile(displayName = command.displayName).fold(
                        onSuccess = { emit(AccountEvent.Internal.VisibilityLoaded(it)) },
                        onFailure = {
                            if (it is CancellationException) throw it
                            emit(AccountEvent.Internal.VisibilityFailed(wasChange = false))
                        },
                    )
                is AccountCommand.SetProfileOpen ->
                    social.updateMyPublicProfile(isOpen = command.isOpen).fold(
                        onSuccess = { emit(AccountEvent.Internal.VisibilityLoaded(it)) },
                        onFailure = {
                            if (it is CancellationException) throw it
                            emit(AccountEvent.Internal.VisibilityFailed(wasChange = true))
                        },
                    )
                is AccountCommand.Rename -> accounts.rename(command.firstName, command.lastName).fold(
                    onSuccess = { account ->
                        // Другие люди видят имя из публичного профиля; без связи оно обновится при следующем входе.
                        social.updateMyPublicProfile(displayName = account.fullName)
                            .onFailure { if (it is CancellationException) throw it }
                        emit(AccountEvent.Internal.Saved(account))
                    },
                    onFailure = {
                        if (it is CancellationException) throw it
                        emit(AccountEvent.Internal.SaveFailed(it))
                    },
                )
            }
        }
    }
}

data class AccountUiState(
    val firstName: String = "",
    val lastName: String = "",
    val username: String = "",
    val email: String = "",
    val isSaving: Boolean = false,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val visibility: VisibilityUiModel = VisibilityUiModel.Loading,
    val isVisibilityBusy: Boolean = false,
)

class AccountUiStateMapper : UiStateMapper<AccountState, AccountUiState> {
    override fun map(state: AccountState): AccountUiState {
        val saved = (state.content as? AccountState.Content.Ready)?.saved
        return AccountUiState(
            firstName = state.firstName,
            lastName = state.lastName,
            username = saved?.username?.takeIf { it.isNotBlank() } ?: "—",
            email = saved?.email?.takeIf { it.isNotBlank() } ?: "—",
            isSaving = state.isSaving,
            isLoading = state.content == AccountState.Content.Loading,
            errorMessage = (state.content as? AccountState.Content.Error)?.message,
            visibility = when (val visibility = state.visibility) {
                VisibilityState.Loading -> VisibilityUiModel.Loading
                VisibilityState.Unavailable -> VisibilityUiModel.Unavailable
                is VisibilityState.Loaded -> VisibilityUiModel.Loaded(
                    isOpen = visibility.profile.isOpen,
                    followersLabel = CountFormatter.followers(visibility.profile.followersCount),
                )
            },
            isVisibilityBusy = state.isVisibilityBusy,
        )
    }
}
