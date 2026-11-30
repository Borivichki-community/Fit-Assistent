package dev.andre.nutritionist.presentation.coachdirectory

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.presentation.formatters.AuthorNameFormatter
import dev.andre.nutritionist.presentation.formatters.CountFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Список тренеров, который листается порциями. */
data class CoachDirectoryState(
    val coaches: List<PublicProfile> = emptyList(),
    /** null — дальше ничего нет. */
    val nextPageToken: String? = null,
    val isLoading: Boolean = false,
    val hasFailed: Boolean = false,
    val isLoaded: Boolean = false,
)

sealed interface CoachDirectoryEvent {
    sealed interface Ui : CoachDirectoryEvent {
        data object Load : Ui
        data object LoadMore : Ui
    }

    sealed interface Internal : CoachDirectoryEvent {
        data class Loaded(val pageToken: String?, val coaches: List<PublicProfile>, val nextPageToken: String?) :
            Internal

        data object LoadFailed : Internal
    }
}

sealed interface CoachDirectoryCommand {
    /** @param pageToken null — первая порция. */
    data class Load(val pageToken: String?) : CoachDirectoryCommand
}

class CoachDirectoryUpdate :
    DslUpdate<CoachDirectoryState, CoachDirectoryEvent, CoachDirectoryCommand, Nothing>() {

    override fun NextBuilder<CoachDirectoryState, CoachDirectoryCommand, Nothing>.update(event: CoachDirectoryEvent) {
        when (event) {
            CoachDirectoryEvent.Ui.Load -> load(pageToken = null)

            CoachDirectoryEvent.Ui.LoadMore -> {
                val token = state.nextPageToken
                // Повтор после неудачной первой порции начинает сначала.
                if (token == null && state.isLoaded) return
                load(token)
            }

            is CoachDirectoryEvent.Internal.Loaded -> state {
                val shown = if (event.pageToken == null) emptyList() else coaches
                copy(
                    coaches = (shown + event.coaches).distinctBy { it.userId },
                    nextPageToken = event.nextPageToken,
                    isLoading = false,
                    hasFailed = false,
                    isLoaded = true,
                )
            }

            CoachDirectoryEvent.Internal.LoadFailed -> state { copy(isLoading = false, hasFailed = true) }
        }
    }

    private fun NextBuilder<CoachDirectoryState, CoachDirectoryCommand, Nothing>.load(pageToken: String?) {
        if (state.isLoading) return
        state { copy(isLoading = true, hasFailed = false) }
        commands(CoachDirectoryCommand.Load(pageToken))
    }
}

class CoachDirectoryCommandsFlowHandler(
    private val socialRepository: SocialRepository,
) : CommandsFlowHandler<CoachDirectoryCommand, CoachDirectoryEvent> {

    override fun handle(commands: Flow<CoachDirectoryCommand>): Flow<CoachDirectoryEvent> = flow {
        commands.collect { command ->
            when (command) {
                is CoachDirectoryCommand.Load -> emit(
                    socialRepository.listCoaches(command.pageToken).fold(
                        onSuccess = {
                            CoachDirectoryEvent.Internal.Loaded(command.pageToken, it.items, it.nextPageToken)
                        },
                        onFailure = {
                            if (it is CancellationException) throw it
                            CoachDirectoryEvent.Internal.LoadFailed
                        },
                    ),
                )
            }
        }
    }
}

data class CoachListItemUi(
    val id: UserId,
    val name: String,
    val followersLabel: String,
    val about: String?,
    val avatar: PhotoRef?,
)

data class CoachDirectoryUiState(
    val coaches: List<CoachListItemUi> = emptyList(),
    val isLoading: Boolean = false,
    /** Сообщение под списком: пустой список или неудачная загрузка. */
    val message: String? = null,
    val canRetry: Boolean = false,
    val canLoadMore: Boolean = false,
)

class CoachDirectoryUiStateMapper : UiStateMapper<CoachDirectoryState, CoachDirectoryUiState> {
    override fun map(state: CoachDirectoryState): CoachDirectoryUiState = CoachDirectoryUiState(
        coaches = state.coaches.map { coach ->
            CoachListItemUi(
                id = coach.userId,
                name = AuthorNameFormatter.format(coach.userId, coach.displayName),
                followersLabel = CountFormatter.followers(coach.followersCount),
                about = coach.coachingAbout.takeIf { it.isNotBlank() },
                avatar = coach.avatarImageId?.let { PhotoRef(PhotoKind.AVATAR, it) },
            )
        },
        isLoading = state.isLoading,
        message = when {
            state.hasFailed -> "Список тренеров не загрузился: нужна связь с сервером"
            state.isLoaded && state.coaches.isEmpty() -> "Пока никто не предлагает сопровождение"
            else -> null
        },
        canRetry = state.hasFailed && !state.isLoading,
        canLoadMore = !state.hasFailed && !state.isLoading && state.nextPageToken != null,
    )
}
