package dev.andre.nutritionist.presentation.coachdirectory

import dev.andre.nutritionist.domain.model.CoachWork
import dev.andre.nutritionist.domain.model.CoverGradient
import dev.andre.nutritionist.presentation.coachcard.CoachCoverUi
import dev.andre.nutritionist.presentation.coachcard.toUi
import dev.andre.nutritionist.presentation.formatters.CoachWorkFormatter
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
    // Фильтры по городу и залу видны сразу: поиск тренера начинается с них.
    val isSearchOpen: Boolean = true,
    /** Имя тренера: отбирает уже загруженный список. */
    val query: String = "",
    /** Что набрано в поиске. */
    val draft: CoachWork = CoachWork(),
    /** По чему отобран показанный список. */
    val filter: CoachWork = CoachWork(),
)

sealed interface CoachDirectoryEvent {
    sealed interface Ui : CoachDirectoryEvent {
        data object Load : Ui
        data object LoadMore : Ui
        data object SearchToggled : Ui
        data class QueryChanged(val query: String) : Ui
        data class DraftChanged(val draft: CoachWork) : Ui
        data object SearchClicked : Ui
        data object SearchCleared : Ui
    }

    sealed interface Internal : CoachDirectoryEvent {
        data class Loaded(
            val pageToken: String?,
            val coaches: List<PublicProfile>,
            val nextPageToken: String?,
            val filter: CoachWork = CoachWork(),
        ) : Internal

        data class LoadFailed(val filter: CoachWork = CoachWork()) : Internal
    }
}

sealed interface CoachDirectoryCommand {
    /** @param pageToken null — первая порция. */
    data class Load(val pageToken: String?, val filter: CoachWork = CoachWork()) : CoachDirectoryCommand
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

            CoachDirectoryEvent.Ui.SearchToggled -> state { copy(isSearchOpen = !isSearchOpen) }
            is CoachDirectoryEvent.Ui.QueryChanged -> state { copy(query = event.query.take(MAX_QUERY)) }

            is CoachDirectoryEvent.Ui.DraftChanged -> state { copy(draft = event.draft.limited()) }

            CoachDirectoryEvent.Ui.SearchClicked -> search(state.draft.trimmed())

            CoachDirectoryEvent.Ui.SearchCleared -> {
                state { copy(draft = CoachWork()) }
                if (state.filter != CoachWork()) search(CoachWork())
            }

            // Ответ на прежний поиск уже не нужен.
            is CoachDirectoryEvent.Internal.Loaded -> if (event.filter == state.filter) state {
                val shown = if (event.pageToken == null) emptyList() else coaches
                copy(
                    coaches = (shown + event.coaches).distinctBy { it.userId },
                    nextPageToken = event.nextPageToken,
                    isLoading = false,
                    hasFailed = false,
                    isLoaded = true,
                )
            }

            is CoachDirectoryEvent.Internal.LoadFailed -> if (event.filter == state.filter) {
                state { copy(isLoading = false, hasFailed = true) }
            }
        }
    }

    private fun NextBuilder<CoachDirectoryState, CoachDirectoryCommand, Nothing>.load(pageToken: String?) {
        if (state.isLoading) return
        state { copy(isLoading = true, hasFailed = false) }
        commands(CoachDirectoryCommand.Load(pageToken, state.filter))
    }

    /** Новый отбор начинает список сначала, даже если прежний ещё грузится. */
    private fun NextBuilder<CoachDirectoryState, CoachDirectoryCommand, Nothing>.search(filter: CoachWork) {
        state {
            copy(
                filter = filter,
                draft = filter,
                coaches = emptyList(),
                nextPageToken = null,
                isLoaded = false,
                isLoading = true,
                hasFailed = false,
                isSearchOpen = false,
            )
        }
        commands(CoachDirectoryCommand.Load(null, filter))
    }
}

class CoachDirectoryCommandsFlowHandler(
    private val socialRepository: SocialRepository,
) : CommandsFlowHandler<CoachDirectoryCommand, CoachDirectoryEvent> {

    override fun handle(commands: Flow<CoachDirectoryCommand>): Flow<CoachDirectoryEvent> = flow {
        commands.collect { command ->
            when (command) {
                is CoachDirectoryCommand.Load -> emit(
                    socialRepository.listCoaches(command.pageToken, command.filter).fold(
                        onSuccess = {
                            CoachDirectoryEvent.Internal.Loaded(
                                command.pageToken,
                                it.items,
                                it.nextPageToken,
                                command.filter,
                            )
                        },
                        onFailure = {
                            if (it is CancellationException) throw it
                            CoachDirectoryEvent.Internal.LoadFailed(command.filter)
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
    val workLabel: String? = null,
    /** Фон шапки, выбранный тренером. */
    val cover: CoachCoverUi = CoachCoverUi.Gradient(CoverGradient.EMERALD),
)

data class CoachDirectoryUiState(
    val coaches: List<CoachListItemUi> = emptyList(),
    val isLoading: Boolean = false,
    /** Сообщение под списком: пустой список или неудачная загрузка. */
    val message: String? = null,
    val canRetry: Boolean = false,
    val canLoadMore: Boolean = false,
    val isSearchOpen: Boolean = false,
    val query: String = "",
    val draft: CoachWork = CoachWork(),
    /** По чему отобран список; null — показаны все. */
    val filterLabel: String? = null,
)

class CoachDirectoryUiStateMapper : UiStateMapper<CoachDirectoryState, CoachDirectoryUiState> {
    override fun map(state: CoachDirectoryState): CoachDirectoryUiState = CoachDirectoryUiState(
        query = state.query,
        coaches = state.coaches.filter { coach ->
            val query = state.query.trim()
            query.isEmpty() || coach.displayName.orEmpty().contains(query, ignoreCase = true) ||
                coach.coachingAbout.contains(query, ignoreCase = true)
        }.map { coach ->
            CoachListItemUi(
                id = coach.userId,
                name = AuthorNameFormatter.format(coach.userId, coach.displayName),
                followersLabel = CountFormatter.followers(coach.followersCount),
                about = coach.coachingAbout.takeIf { it.isNotBlank() },
                avatar = coach.avatarImageId?.let { PhotoRef(PhotoKind.AVATAR, it) },
                workLabel = CoachWorkFormatter.format(coach.work),
                cover = coach.coachCover.toUi(),
            )
        },
        isLoading = state.isLoading,
        message = when {
            state.hasFailed -> "Список тренеров не загрузился: нужна связь с сервером"
            state.isLoaded && state.coaches.isEmpty() && state.filter != CoachWork() ->
                "Никого не нашлось. Измените условия поиска"
            state.isLoaded && state.coaches.isEmpty() -> "Пока никто не предлагает сопровождение"
            else -> null
        },
        canRetry = state.hasFailed && !state.isLoading,
        canLoadMore = !state.hasFailed && !state.isLoading && state.nextPageToken != null,
        isSearchOpen = state.isSearchOpen,
        draft = state.draft,
        filterLabel = CoachWorkFormatter.format(state.filter),
    )
}

private const val MAX_QUERY = 60
