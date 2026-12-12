package dev.andre.nutritionist.presentation.publications

import dev.andre.nutritionist.presentation.coachcard.toUi

import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.presentation.model.LinkShare
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.repository.SafetyRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.domain.usecase.CopyFromAuthorUseCase
import dev.andre.nutritionist.domain.usecase.GetPublicationsUseCase
import dev.andre.nutritionist.domain.usecase.Publications
import dev.andre.nutritionist.presentation.formatters.AuthorNameFormatter
import dev.andre.nutritionist.presentation.formatters.CountFormatter
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow

data class AuthorPageState(
    val authorId: UserId = UserId(""),
    val isOwnPage: Boolean = false,
    val isFollowBusy: Boolean = false,
    val isBlocked: Boolean = false,
    val isBlockBusy: Boolean = false,
    val copying: PublicationRef? = null,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data class Success(val profile: PublicProfile, val publications: Publications) : Content
        data object Error : Content
    }
}

sealed interface AuthorPageEvent {
    sealed interface Ui : AuthorPageEvent {
        data class Load(val authorId: UserId, val currentUserId: UserId?) : Ui
        data object Retry : Ui
        data object FollowClicked : Ui
        data object BlockClicked : Ui
        data class CopyClicked(val ref: PublicationRef) : Ui
    }

    sealed interface Internal : AuthorPageEvent {
        data class Loaded(
            val profile: PublicProfile,
            val publications: Publications,
            val isBlocked: Boolean = false,
        ) : Internal
        data class BlockChanged(val isBlocked: Boolean) : Internal
        data class BlockFailed(val error: Throwable) : Internal
        data object LoadFailed : Internal
        data class FollowChanged(val profile: PublicProfile) : Internal
        data object FollowFailed : Internal
        data object Copied : Internal
        data class CopyFailed(val profileClosed: Boolean) : Internal
    }
}

sealed interface AuthorPageCommand {
    data class Load(val authorId: UserId) : AuthorPageCommand
    data class SetFollow(val authorId: UserId, val follow: Boolean) : AuthorPageCommand
    data class SetBlocked(val authorId: UserId, val blocked: Boolean) : AuthorPageCommand
    data class Copy(val authorId: UserId, val ref: PublicationRef, val publications: Publications) : AuthorPageCommand
}

sealed interface AuthorPageNews {
    data class ShowMessage(val message: String) : AuthorPageNews
}

class AuthorPageUpdate : DslUpdate<AuthorPageState, AuthorPageEvent, AuthorPageCommand, AuthorPageNews>() {

    override fun NextBuilder<AuthorPageState, AuthorPageCommand, AuthorPageNews>.update(event: AuthorPageEvent) {
        val success = state.content as? AuthorPageState.Content.Success
        when (event) {
            is AuthorPageEvent.Ui.Load -> {
                state {
                    copy(
                        authorId = event.authorId,
                        isOwnPage = event.authorId == event.currentUserId,
                        content = if (success != null && authorId == event.authorId) {
                            success
                        } else {
                            AuthorPageState.Content.Loading
                        },
                    )
                }
                commands(AuthorPageCommand.Load(event.authorId))
            }

            AuthorPageEvent.Ui.Retry -> {
                state { copy(content = AuthorPageState.Content.Loading) }
                commands(AuthorPageCommand.Load(state.authorId))
            }

            AuthorPageEvent.Ui.FollowClicked -> {
                val profile = success?.profile ?: return
                if (state.isOwnPage || state.isFollowBusy) return
                // Отписаться можно и от закрытого профиля.
                if (!profile.isOpen && !profile.followedByMe) return
                state { copy(isFollowBusy = true) }
                commands(AuthorPageCommand.SetFollow(state.authorId, !profile.followedByMe))
            }

            is AuthorPageEvent.Ui.CopyClicked -> {
                if (success == null || state.isOwnPage || state.copying != null || !success.profile.isOpen) return
                state { copy(copying = event.ref) }
                commands(AuthorPageCommand.Copy(state.authorId, event.ref, success.publications))
            }

            AuthorPageEvent.Ui.BlockClicked -> {
                if (success == null || state.isOwnPage || state.isBlockBusy) return
                state { copy(isBlockBusy = true) }
                commands(AuthorPageCommand.SetBlocked(state.authorId, !state.isBlocked))
            }

            is AuthorPageEvent.Internal.Loaded -> state {
                copy(
                    content = AuthorPageState.Content.Success(event.profile, event.publications),
                    isBlocked = event.isBlocked,
                )
            }

            is AuthorPageEvent.Internal.BlockChanged -> {
                state { copy(isBlockBusy = false, isBlocked = event.isBlocked) }
                news(
                    AuthorPageNews.ShowMessage(
                        if (event.isBlocked) "Пользователь заблокирован" else "Пользователь разблокирован",
                    ),
                )
                if (!event.isBlocked) commands(AuthorPageCommand.Load(state.authorId))
            }

            is AuthorPageEvent.Internal.BlockFailed -> {
                state { copy(isBlockBusy = false) }
                news(AuthorPageNews.ShowMessage(ErrorMessageFormatter.format(event.error, "Не удалось изменить список")))
            }

            AuthorPageEvent.Internal.LoadFailed -> state { copy(content = AuthorPageState.Content.Error) }

            is AuthorPageEvent.Internal.FollowChanged -> {
                state {
                    copy(
                        isFollowBusy = false,
                        content = if (success == null) content else success.copy(profile = event.profile),
                    )
                }
                news(
                    AuthorPageNews.ShowMessage(
                        if (event.profile.followedByMe) "Вы подписались на автора" else "Подписка отменена",
                    ),
                )
            }

            AuthorPageEvent.Internal.FollowFailed -> {
                state { copy(isFollowBusy = false) }
                news(AuthorPageNews.ShowMessage("Не удалось изменить подписку"))
            }

            AuthorPageEvent.Internal.Copied -> {
                state { copy(copying = null) }
                news(AuthorPageNews.ShowMessage("Скопировано в «Избранное»"))
            }

            is AuthorPageEvent.Internal.CopyFailed -> {
                state { copy(copying = null) }
                news(
                    AuthorPageNews.ShowMessage(
                        if (event.profileClosed) "Автор закрыл копирование" else "Не удалось скопировать",
                    ),
                )
                if (event.profileClosed) commands(AuthorPageCommand.Load(state.authorId))
            }
        }
    }
}

class AuthorPageCommandsFlowHandler(
    private val socialRepository: SocialRepository,
    private val getPublications: GetPublicationsUseCase,
    private val copyFromAuthor: CopyFromAuthorUseCase,
    private val profileRepository: ProfileRepository,
    private val userIdProvider: UserIdProvider,
    private val safety: SafetyRepository? = null,
    /** На своей странице фон шапки берётся с телефона: выбранный без связи виден сразу. */
    private val covers: dev.andre.nutritionist.domain.repository.CoachCoverRepository? = null,
) : CommandsFlowHandler<AuthorPageCommand, AuthorPageEvent> {

    override fun handle(commands: Flow<AuthorPageCommand>): Flow<AuthorPageEvent> = flow {
        commands.collect { command ->
            when (command) {
                is AuthorPageCommand.Load -> emit(load(command.authorId))

                is AuthorPageCommand.SetFollow -> emit(
                    socialRepository.setFollow(command.authorId, command.follow).fold(
                        onSuccess = { AuthorPageEvent.Internal.FollowChanged(it) },
                        onFailure = { AuthorPageEvent.Internal.FollowFailed },
                    ),
                )

                is AuthorPageCommand.Copy -> emit(copy(command))

                is AuthorPageCommand.SetBlocked -> safety?.let { repository ->
                    emit(
                        repository.setUserBlocked(command.authorId, command.blocked).fold(
                            onSuccess = { AuthorPageEvent.Internal.BlockChanged(command.authorId in it) },
                            onFailure = {
                                if (it is CancellationException) throw it
                                AuthorPageEvent.Internal.BlockFailed(it)
                            },
                        ),
                    )
                }
            }
        }
    }

    private suspend fun load(authorId: UserId): AuthorPageEvent {
        val profile = socialRepository.getPublicProfiles(listOf(authorId)).getOrNull()
            ?.firstOrNull { it.userId == authorId }
            ?.let { found ->
                val repository = covers
                if (repository != null && userIdProvider.getUserId() == authorId) {
                    found.copy(coachCover = repository.reconcile(authorId, found.coachCover).cover)
                } else {
                    found
                }
            }
        val publications = getPublications(authorId).getOrNull()
        return if (profile == null || publications == null) {
            AuthorPageEvent.Internal.LoadFailed
        } else {
            val isBlocked = safety?.savedBlockedUsers()?.contains(authorId) == true
            AuthorPageEvent.Internal.Loaded(profile, publications, isBlocked)
        }
    }

    private suspend fun copy(command: AuthorPageCommand.Copy): AuthorPageEvent {
        val result = when (val ref = command.ref) {
            is PublicationRef.Recipe -> {
                val recipe = command.publications.recipes.firstOrNull { it.id == ref.id }
                    ?: return AuthorPageEvent.Internal.CopyFailed(profileClosed = false)
                copyFromAuthor.recipe(command.authorId, recipe)
            }
            is PublicationRef.Product -> {
                val product = command.publications.products.firstOrNull { it.id == ref.id }
                    ?: return AuthorPageEvent.Internal.CopyFailed(profileClosed = false)
                val regionId = userIdProvider.getUserId()
                    ?.let { profileRepository.observeProfile(it).firstOrNull() }
                    ?.regionId
                copyFromAuthor.product(command.authorId, product, regionId)
            }
        }
        return result.fold(
            onSuccess = { AuthorPageEvent.Internal.Copied },
            onFailure = {
                if (it is CancellationException) throw it
                AuthorPageEvent.Internal.CopyFailed(profileClosed = it is DomainError.Forbidden)
            },
        )
    }
}

data class AuthorPageUiState(val content: Content = Content.Loading) {
    sealed interface Content {
        data object Loading : Content
        data class Success(
            val name: String,
            val followersLabel: String,
            val statusLabel: String?,
            val followLabel: String?,
            val isFollowEnabled: Boolean,
            val canCopy: Boolean,
            val recipes: List<PublicationItemUiModel>,
            val products: List<PublicationItemUiModel>,
            val avatar: PhotoRef? = null,
            val share: LinkShare? = null,
            /** Null на своей странице: себя не блокируют и на себя не жалуются. */
            val blockLabel: String? = null,
            val isBlockEnabled: Boolean = false,
            /** Фон шапки: у тренера — выбранный в анкете. */
            val cover: dev.andre.nutritionist.presentation.coachcard.CoachCoverUi =
                dev.andre.nutritionist.presentation.coachcard.CoachCoverUi.Gradient(
                    dev.andre.nutritionist.domain.model.CoverGradient.EMERALD,
                ),
        ) : Content

        data class Error(val message: String) : Content
    }
}

class AuthorPageUiStateMapper : UiStateMapper<AuthorPageState, AuthorPageUiState> {
    override fun map(state: AuthorPageState): AuthorPageUiState = AuthorPageUiState(
        content = when (val c = state.content) {
            AuthorPageState.Content.Loading -> AuthorPageUiState.Content.Loading
            AuthorPageState.Content.Error -> AuthorPageUiState.Content.Error("Не удалось открыть страницу автора")
            is AuthorPageState.Content.Success -> {
                val profile = c.profile
                AuthorPageUiState.Content.Success(
                    name = AuthorNameFormatter.format(profile.userId, profile.displayName),
                    followersLabel = CountFormatter.followers(profile.followersCount),
                    blockLabel = when {
                        state.isOwnPage -> null
                        state.isBlocked -> "Разблокировать"
                        else -> "Заблокировать"
                    },
                    isBlockEnabled = !state.isBlockBusy,
                    statusLabel = when {
                        state.isOwnPage -> "Так вашу страницу видят другие"
                        state.isBlocked -> "Вы заблокировали пользователя: его рецепты и продукты не показываются"
                        !profile.isOpen -> "Автор закрыл профиль: подписка и копирование недоступны"
                        else -> null
                    },
                    followLabel = when {
                        state.isOwnPage || state.isBlocked -> null
                        profile.followedByMe -> "Отписаться"
                        else -> "Подписаться"
                    },
                    isFollowEnabled = !state.isFollowBusy && (profile.isOpen || profile.followedByMe),
                    canCopy = !state.isOwnPage && !state.isBlocked && profile.isOpen,
                    recipes = c.publications.recipes.takeUnless { state.isBlocked }.orEmpty()
                        .map { PublicationItemMapper.map(it, state.copying?.key) },
                    products = c.publications.products.takeUnless { state.isBlocked }.orEmpty()
                        .map { PublicationItemMapper.map(it, state.copying?.key) },
                    avatar = profile.avatarImageId?.let { PhotoRef(PhotoKind.AVATAR, it) },
                    cover = profile.coachCover.toUi(),
                    share = LinkShare(
                        subject = AuthorNameFormatter.format(profile.userId, profile.displayName),
                        link = CardLink.OfProfile(profile.userId),
                    ).takeIf { it.link.isOnServer },
                )
            }
        },
    )
}
