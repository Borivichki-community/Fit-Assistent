package dev.andre.nutritionist.presentation.subscriptions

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
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Авторы, на которых подписан пользователь, новые подписки первыми. */
data class SubscriptionsState(
    val authors: List<PublicProfile> = emptyList(),
    val nextPageToken: String? = null,
    val isLoading: Boolean = false,
    val isLoaded: Boolean = false,
    val hasFailed: Boolean = false,
    val unfollowing: Set<UserId> = emptySet(),
)

sealed interface SubscriptionsEvent {
    sealed interface Ui : SubscriptionsEvent {
        /** Экран показан: на странице автора подписка могла измениться. */
        data object Opened : Ui
        data object LoadMore : Ui
        data object Retry : Ui
        data class UnfollowClicked(val authorId: UserId) : Ui
    }

    sealed interface Internal : SubscriptionsEvent {
        data class Loaded(val pageToken: String?, val authors: List<PublicProfile>, val nextPageToken: String?) : Internal
        data object LoadFailed : Internal
        data class Unfollowed(val authorId: UserId) : Internal
        data class UnfollowFailed(val authorId: UserId, val error: Throwable) : Internal
    }
}

sealed interface SubscriptionsCommand {
    data class Load(val pageToken: String?) : SubscriptionsCommand
    data class Unfollow(val authorId: UserId) : SubscriptionsCommand
}

sealed interface SubscriptionsNews {
    data class ShowMessage(val message: String) : SubscriptionsNews
}

class SubscriptionsUpdate :
    DslUpdate<SubscriptionsState, SubscriptionsEvent, SubscriptionsCommand, SubscriptionsNews>() {

    override fun NextBuilder<SubscriptionsState, SubscriptionsCommand, SubscriptionsNews>.update(event: SubscriptionsEvent) {
        when (event) {
            SubscriptionsEvent.Ui.Opened, SubscriptionsEvent.Ui.Retry -> load(null)
            SubscriptionsEvent.Ui.LoadMore -> state.nextPageToken?.let { load(it) }
            is SubscriptionsEvent.Ui.UnfollowClicked -> if (event.authorId !in state.unfollowing) {
                state { copy(unfollowing = unfollowing + event.authorId) }
                commands(SubscriptionsCommand.Unfollow(event.authorId))
            }
            is SubscriptionsEvent.Internal.Loaded -> state {
                val shown = if (event.pageToken == null) event.authors else (authors + event.authors).distinctBy { it.userId }
                copy(authors = shown, nextPageToken = event.nextPageToken, isLoading = false, isLoaded = true, hasFailed = false)
            }
            // Уже показанные подписки неудачная загрузка не убирает.
            SubscriptionsEvent.Internal.LoadFailed -> state { copy(isLoading = false, hasFailed = true) }
            is SubscriptionsEvent.Internal.Unfollowed -> state {
                copy(authors = authors.filterNot { it.userId == event.authorId }, unfollowing = unfollowing - event.authorId)
            }
            is SubscriptionsEvent.Internal.UnfollowFailed -> {
                state { copy(unfollowing = unfollowing - event.authorId) }
                news(SubscriptionsNews.ShowMessage(ErrorMessageFormatter.format(event.error, "Не удалось отписаться")))
            }
        }
    }

    private fun NextBuilder<SubscriptionsState, SubscriptionsCommand, SubscriptionsNews>.load(pageToken: String?) {
        if (state.isLoading) return
        state { copy(isLoading = true, hasFailed = false) }
        commands(SubscriptionsCommand.Load(pageToken))
    }
}

class SubscriptionsCommandsFlowHandler(
    private val social: SocialRepository,
) : CommandsFlowHandler<SubscriptionsCommand, SubscriptionsEvent> {

    override fun handle(commands: Flow<SubscriptionsCommand>): Flow<SubscriptionsEvent> = flow {
        commands.collect { command ->
            when (command) {
                is SubscriptionsCommand.Load -> emit(
                    social.listFollowing(command.pageToken).fold(
                        onSuccess = { SubscriptionsEvent.Internal.Loaded(command.pageToken, it.items, it.nextPageToken) },
                        onFailure = {
                            if (it is CancellationException) throw it
                            SubscriptionsEvent.Internal.LoadFailed
                        },
                    ),
                )
                is SubscriptionsCommand.Unfollow -> emit(
                    social.setFollow(command.authorId, follow = false).fold(
                        onSuccess = { SubscriptionsEvent.Internal.Unfollowed(command.authorId) },
                        onFailure = {
                            if (it is CancellationException) throw it
                            SubscriptionsEvent.Internal.UnfollowFailed(command.authorId, it)
                        },
                    ),
                )
            }
        }
    }
}

data class SubscriptionUi(
    val id: UserId,
    val name: String,
    val followersLabel: String,
    val avatar: PhotoRef?,
    val isBusy: Boolean,
)

data class SubscriptionsUiState(
    val authors: List<SubscriptionUi> = emptyList(),
    val isLoading: Boolean = false,
    val message: String? = null,
    val canRetry: Boolean = false,
    val canLoadMore: Boolean = false,
)

class SubscriptionsUiStateMapper : UiStateMapper<SubscriptionsState, SubscriptionsUiState> {
    override fun map(state: SubscriptionsState): SubscriptionsUiState = SubscriptionsUiState(
        authors = state.authors.map { author ->
            SubscriptionUi(
                id = author.userId,
                name = AuthorNameFormatter.format(author.userId, author.displayName),
                followersLabel = CountFormatter.followers(author.followersCount),
                avatar = author.avatarImageId?.let { PhotoRef(PhotoKind.AVATAR, it) },
                isBusy = author.userId in state.unfollowing,
            )
        },
        isLoading = state.isLoading,
        message = when {
            state.hasFailed -> "Подписки не загрузились: нужна связь с сервером"
            state.isLoaded && state.authors.isEmpty() ->
                "Вы пока ни на кого не подписаны. Подписаться можно на странице автора рецепта, продукта или тренера"
            else -> null
        },
        canRetry = state.hasFailed && !state.isLoading,
        canLoadMore = !state.hasFailed && !state.isLoading && state.nextPageToken != null,
    )
}
