package dev.andre.nutritionist.presentation.blocked

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.SafetyRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.presentation.formatters.AuthorNameFormatter
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

data class BlockedUser(val userId: UserId, val displayName: String)

/** Чёрный список с возможностью разблокировать. Без связи виден список, сохранённый на устройстве. */
data class BlockedState(
    val users: List<BlockedUser> = emptyList(),
    val isLoading: Boolean = false,
    val isLoaded: Boolean = false,
    val hasFailed: Boolean = false,
    val unblocking: Set<UserId> = emptySet(),
)

sealed interface BlockedEvent {
    sealed interface Ui : BlockedEvent {
        data object Opened : Ui
        data class UnblockClicked(val userId: UserId) : Ui
    }

    sealed interface Internal : BlockedEvent {
        data class Loaded(val users: List<BlockedUser>, val isComplete: Boolean) : Internal
        data class Unblocked(val userId: UserId) : Internal
        data class UnblockFailed(val userId: UserId, val error: Throwable) : Internal
    }
}

sealed interface BlockedCommand {
    data object Load : BlockedCommand
    data class Unblock(val userId: UserId) : BlockedCommand
}

sealed interface BlockedNews {
    data class ShowMessage(val message: String) : BlockedNews
}

class BlockedUpdate : DslUpdate<BlockedState, BlockedEvent, BlockedCommand, BlockedNews>() {

    override fun NextBuilder<BlockedState, BlockedCommand, BlockedNews>.update(event: BlockedEvent) {
        when (event) {
            BlockedEvent.Ui.Opened -> if (!state.isLoading) {
                state { copy(isLoading = true, hasFailed = false) }
                commands(BlockedCommand.Load)
            }
            is BlockedEvent.Ui.UnblockClicked -> if (event.userId !in state.unblocking) {
                state { copy(unblocking = unblocking + event.userId) }
                commands(BlockedCommand.Unblock(event.userId))
            }
            is BlockedEvent.Internal.Loaded -> state {
                copy(users = event.users, isLoading = false, isLoaded = true, hasFailed = !event.isComplete)
            }
            is BlockedEvent.Internal.Unblocked -> state {
                copy(users = users.filterNot { it.userId == event.userId }, unblocking = unblocking - event.userId)
            }
            is BlockedEvent.Internal.UnblockFailed -> {
                state { copy(unblocking = unblocking - event.userId) }
                news(BlockedNews.ShowMessage(ErrorMessageFormatter.format(event.error, "Не удалось разблокировать")))
            }
        }
    }
}

class BlockedCommandsFlowHandler(
    private val safety: SafetyRepository,
    private val social: SocialRepository,
) : CommandsFlowHandler<BlockedCommand, BlockedEvent> {

    override fun handle(commands: Flow<BlockedCommand>): Flow<BlockedEvent> = flow {
        commands.collect { command ->
            when (command) {
                BlockedCommand.Load -> {
                    val loaded = safety.loadBlockedUsers()
                    val ids = loaded.getOrDefault(safety.savedBlockedUsers()).toList()
                    val names = if (ids.isEmpty()) {
                        emptyMap()
                    } else {
                        social.getPublicProfiles(ids).getOrDefault(emptyList()).associate { it.userId to it.displayName }
                    }
                    val users = ids.map { BlockedUser(it, names[it].orEmpty()) }
                    emit(BlockedEvent.Internal.Loaded(users, loaded.isSuccess))
                }
                is BlockedCommand.Unblock -> emit(
                    safety.setUserBlocked(command.userId, blocked = false).fold(
                        onSuccess = { BlockedEvent.Internal.Unblocked(command.userId) },
                        onFailure = { BlockedEvent.Internal.UnblockFailed(command.userId, it) },
                    ),
                )
            }
        }
    }
}

data class BlockedUserUi(val id: UserId, val name: String, val isBusy: Boolean)

data class BlockedUiState(
    val users: List<BlockedUserUi> = emptyList(),
    val isLoading: Boolean = false,
    val message: String? = null,
    val canRetry: Boolean = false,
)

class BlockedUiStateMapper : UiStateMapper<BlockedState, BlockedUiState> {
    override fun map(state: BlockedState): BlockedUiState = BlockedUiState(
        users = state.users.map {
            BlockedUserUi(it.userId, AuthorNameFormatter.format(it.userId, it.displayName), it.userId in state.unblocking)
        },
        isLoading = state.isLoading,
        message = when {
            state.hasFailed -> "Список не обновился: нужна связь с сервером"
            state.isLoaded && state.users.isEmpty() ->
                "Здесь пусто. Заблокировать пользователя можно на его странице"
            else -> null
        },
        canRetry = state.hasFailed && !state.isLoading,
    )
}
