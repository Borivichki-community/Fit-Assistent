package dev.andre.nutritionist.presentation.publications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.presentation.formatters.AuthorNameFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Значок автора в карточке чужого продукта или рецепта. */
data class AuthorBadgeState(
    val content: Content = Content.Hidden,
) {
    sealed interface Content {
        /** Автора нет, это сам пользователь или профиль не удалось получить. */
        data object Hidden : Content
        data class Loading(val authorId: UserId) : Content
        data class Shown(val profile: PublicProfile) : Content
    }

    val authorId: UserId?
        get() = when (content) {
            Content.Hidden -> null
            is Content.Loading -> content.authorId
            is Content.Shown -> content.profile.userId
        }
}

sealed interface AuthorBadgeEvent {
    sealed interface Ui : AuthorBadgeEvent {
        /** [authorId] чужого автора; null, когда значок не нужен. */
        data class Bound(val authorId: UserId?) : Ui
        data object Clicked : Ui
    }

    sealed interface Internal : AuthorBadgeEvent {
        data class Loaded(val profile: PublicProfile) : Internal
        data class Unavailable(val authorId: UserId) : Internal
    }
}

sealed interface AuthorBadgeCommand {
    data class Load(val authorId: UserId) : AuthorBadgeCommand
}

sealed interface AuthorBadgeNews {
    data class OpenAuthor(val authorId: UserId) : AuthorBadgeNews
}

data class AuthorBadgeUiState(
    val badge: Badge? = null,
) {
    data class Badge(
        val name: String,
        /** Первая буква имени: показывается, пока нет фото. */
        val initial: String,
        val avatar: PhotoRef?,
    )
}

class AuthorBadgeUpdate :
    DslUpdate<AuthorBadgeState, AuthorBadgeEvent, AuthorBadgeCommand, AuthorBadgeNews>() {

    override fun NextBuilder<AuthorBadgeState, AuthorBadgeCommand, AuthorBadgeNews>.update(event: AuthorBadgeEvent) {
        when (event) {
            is AuthorBadgeEvent.Ui.Bound -> {
                val authorId = event.authorId?.takeIf { it.raw.isNotBlank() }
                if (authorId != state.authorId) {
                    state {
                        copy(
                            content = authorId?.let { AuthorBadgeState.Content.Loading(it) }
                                ?: AuthorBadgeState.Content.Hidden,
                        )
                    }
                    if (authorId != null) commands(AuthorBadgeCommand.Load(authorId))
                }
            }

            AuthorBadgeEvent.Ui.Clicked -> {
                val shown = state.content
                if (shown is AuthorBadgeState.Content.Shown) {
                    news(AuthorBadgeNews.OpenAuthor(shown.profile.userId))
                }
            }

            // Ответы по прежней карточке не должны подменять автора нынешней.
            is AuthorBadgeEvent.Internal.Loaded -> if (event.profile.userId == state.authorId) {
                state { copy(content = AuthorBadgeState.Content.Shown(event.profile)) }
            }

            is AuthorBadgeEvent.Internal.Unavailable -> if (event.authorId == state.authorId) {
                state { copy(content = AuthorBadgeState.Content.Hidden) }
            }
        }
    }
}

class AuthorBadgeCommandsFlowHandler(
    private val socialRepository: SocialRepository,
) : CommandsFlowHandler<AuthorBadgeCommand, AuthorBadgeEvent> {

    override fun handle(commands: Flow<AuthorBadgeCommand>): Flow<AuthorBadgeEvent> = flow {
        commands.collect { command ->
            when (command) {
                is AuthorBadgeCommand.Load -> emit(load(command.authorId))
            }
        }
    }

    private suspend fun load(authorId: UserId): AuthorBadgeEvent {
        val profile = socialRepository.getPublicProfiles(listOf(authorId)).fold(
            onSuccess = { profiles -> profiles.firstOrNull { it.userId == authorId } },
            onFailure = {
                if (it is CancellationException) throw it
                // Карточка работает и без значка: сообщение здесь не нужно.
                null
            },
        )
        return profile?.let { AuthorBadgeEvent.Internal.Loaded(it) }
            ?: AuthorBadgeEvent.Internal.Unavailable(authorId)
    }
}

class AuthorBadgeUiStateMapper : UiStateMapper<AuthorBadgeState, AuthorBadgeUiState> {
    override fun map(state: AuthorBadgeState): AuthorBadgeUiState {
        val profile = (state.content as? AuthorBadgeState.Content.Shown)?.profile
            ?: return AuthorBadgeUiState()
        val name = AuthorNameFormatter.format(profile.userId, profile.displayName)
        return AuthorBadgeUiState(
            badge = AuthorBadgeUiState.Badge(
                name = name,
                initial = name.take(1).uppercase(),
                avatar = profile.avatarImageId?.let { PhotoRef(PhotoKind.AVATAR, it) },
            ),
        )
    }
}

class AuthorBadgeViewModel(
    update: AuthorBadgeUpdate,
    commandsFlowHandler: AuthorBadgeCommandsFlowHandler,
    private val uiStateMapper: AuthorBadgeUiStateMapper,
) : ViewModel() {

    private val store: Store<AuthorBadgeState, AuthorBadgeEvent.Ui, AuthorBadgeNews> =
        KoteaStoreFactory.create(
            initialState = AuthorBadgeState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<AuthorBadgeUiState> =
        store.state
            .map(uiStateMapper::map)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = uiStateMapper.map(store.state.value),
            )

    val news: Flow<AuthorBadgeNews> = store.news

    fun dispatch(event: AuthorBadgeEvent.Ui) {
        store.dispatch(event)
    }
}
