package dev.andre.nutritionist.presentation.publications

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.domain.usecase.GetPublicationsUseCase
import dev.andre.nutritionist.domain.usecase.Publications
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.AuthorStatus
import dev.andre.nutritionist.domain.model.TrustedRequestState
import dev.andre.nutritionist.domain.repository.AuthorStatusRepository
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter

private const val MAX_TRUST_MESSAGE = 500
private const val OFFLINE_MESSAGE = "Нет сети: показаны публикации, сохранённые на устройстве"

data class MyPublicationsState(
    val userId: UserId = UserId(""),
    val confirm: PublicationRef? = null,
    val busy: PublicationRef? = null,
    val content: Content = Content.Loading,
    /** Null, пока статус не получен: без связи раздел о пределе публикаций не показывается. */
    val author: AuthorStatus? = null,
    /** Текст заявки в открытом диалоге; null, когда диалог закрыт. */
    val trustMessage: String? = null,
    val isSendingRequest: Boolean = false,
) {
    sealed interface Content {
        data object Loading : Content
        data class Success(val publications: Publications) : Content
        data object Error : Content
    }
}

sealed interface MyPublicationsEvent {
    sealed interface Ui : MyPublicationsEvent {
        data class Load(val userId: UserId) : Ui
        data object Retry : Ui
        data class UnpublishClicked(val ref: PublicationRef) : Ui
        data object UnpublishConfirmed : Ui
        data object ConfirmDismissed : Ui
        data object TrustRequestClicked : Ui
        data class TrustMessageChanged(val message: String) : Ui
        data object TrustRequestConfirmed : Ui
        data object TrustRequestDismissed : Ui
    }

    sealed interface Internal : MyPublicationsEvent {
        data class Loaded(val publications: Publications, val isFromDevice: Boolean = false) : Internal
        data object LoadFailed : Internal
        data class Unpublished(val ref: PublicationRef) : Internal
        data object UnpublishFailed : Internal
        data class AuthorStatusLoaded(val status: AuthorStatus) : Internal
        data class TrustRequestSent(val status: AuthorStatus) : Internal
        data class TrustRequestFailed(val error: Throwable) : Internal
    }
}

sealed interface MyPublicationsCommand {
    data class Load(val userId: UserId) : MyPublicationsCommand
    data class Unpublish(val ref: PublicationRef) : MyPublicationsCommand
    data object LoadAuthorStatus : MyPublicationsCommand
    data class RequestTrusted(val message: String) : MyPublicationsCommand
}

sealed interface MyPublicationsNews {
    data class ShowMessage(val message: String) : MyPublicationsNews
}

class MyPublicationsUpdate :
    DslUpdate<MyPublicationsState, MyPublicationsEvent, MyPublicationsCommand, MyPublicationsNews>() {

    override fun NextBuilder<MyPublicationsState, MyPublicationsCommand, MyPublicationsNews>.update(
        event: MyPublicationsEvent,
    ) {
        when (event) {
            is MyPublicationsEvent.Ui.Load -> {
                state {
                    // При возврате из карточки список обновляется без мигания загрузкой.
                    copy(
                        userId = event.userId,
                        content = if (content is MyPublicationsState.Content.Success) {
                            content
                        } else {
                            MyPublicationsState.Content.Loading
                        },
                    )
                }
                commands(MyPublicationsCommand.Load(event.userId), MyPublicationsCommand.LoadAuthorStatus)
            }

            MyPublicationsEvent.Ui.Retry -> {
                state { copy(content = MyPublicationsState.Content.Loading) }
                commands(MyPublicationsCommand.Load(state.userId), MyPublicationsCommand.LoadAuthorStatus)
            }

            is MyPublicationsEvent.Ui.UnpublishClicked ->
                if (state.busy == null) state { copy(confirm = event.ref) }

            MyPublicationsEvent.Ui.ConfirmDismissed -> state { copy(confirm = null) }

            MyPublicationsEvent.Ui.UnpublishConfirmed -> {
                val ref = state.confirm ?: return
                state { copy(confirm = null, busy = ref) }
                commands(MyPublicationsCommand.Unpublish(ref))
            }

            is MyPublicationsEvent.Internal.Loaded -> {
                state { copy(content = MyPublicationsState.Content.Success(event.publications)) }
                if (event.isFromDevice) news(MyPublicationsNews.ShowMessage(OFFLINE_MESSAGE))
            }

            MyPublicationsEvent.Internal.LoadFailed -> state { copy(content = MyPublicationsState.Content.Error) }

            is MyPublicationsEvent.Internal.Unpublished -> {
                val success = state.content as? MyPublicationsState.Content.Success
                state {
                    copy(
                        busy = null,
                        content = if (success == null) {
                            content
                        } else {
                            MyPublicationsState.Content.Success(success.publications.without(event.ref))
                        },
                    )
                }
                news(MyPublicationsNews.ShowMessage("Снято с публикации. Материал остался в ваших"))
                commands(MyPublicationsCommand.LoadAuthorStatus)
            }

            MyPublicationsEvent.Ui.TrustRequestClicked -> if (state.author?.canRequestTrust == true) {
                state { copy(trustMessage = "") }
            }

            is MyPublicationsEvent.Ui.TrustMessageChanged -> if (state.trustMessage != null) {
                state { copy(trustMessage = event.message.take(MAX_TRUST_MESSAGE)) }
            }

            MyPublicationsEvent.Ui.TrustRequestDismissed -> state { copy(trustMessage = null) }

            MyPublicationsEvent.Ui.TrustRequestConfirmed -> {
                val message = state.trustMessage ?: return
                if (state.isSendingRequest) return
                state { copy(trustMessage = null, isSendingRequest = true) }
                commands(MyPublicationsCommand.RequestTrusted(message))
            }

            is MyPublicationsEvent.Internal.AuthorStatusLoaded -> state { copy(author = event.status) }

            is MyPublicationsEvent.Internal.TrustRequestSent -> {
                state { copy(author = event.status, isSendingRequest = false) }
                news(MyPublicationsNews.ShowMessage("Заявка отправлена администратору"))
            }

            is MyPublicationsEvent.Internal.TrustRequestFailed -> {
                state { copy(isSendingRequest = false) }
                val message = ErrorMessageFormatter.format(event.error, "Не удалось отправить заявку")
                news(MyPublicationsNews.ShowMessage(message))
            }

            MyPublicationsEvent.Internal.UnpublishFailed -> {
                state { copy(busy = null) }
                news(MyPublicationsNews.ShowMessage("Не удалось снять с публикации"))
            }
        }
    }

    private fun Publications.without(ref: PublicationRef): Publications = when (ref) {
        is PublicationRef.Recipe -> copy(recipes = recipes.filterNot { it.id == ref.id })
        is PublicationRef.Product -> copy(products = products.filterNot { it.id == ref.id })
    }
}

class MyPublicationsCommandsFlowHandler(
    private val getPublications: GetPublicationsUseCase,
    private val recipeCatalogRepository: RecipeCatalogRepository,
    private val catalogRepository: CatalogRepository,
    private val authorStatusRepository: AuthorStatusRepository? = null,
) : CommandsFlowHandler<MyPublicationsCommand, MyPublicationsEvent> {

    private suspend fun load(userId: UserId): MyPublicationsEvent {
        val remote = getPublications(userId)
        remote.getOrNull()?.let { return MyPublicationsEvent.Internal.Loaded(it) }
        if (remote.exceptionOrNull() !is DomainError.NetworkUnavailable) return MyPublicationsEvent.Internal.LoadFailed
        val saved = getPublications.saved(userId)
        return if (saved.recipes.isEmpty() && saved.products.isEmpty()) {
            MyPublicationsEvent.Internal.LoadFailed
        } else {
            MyPublicationsEvent.Internal.Loaded(saved, isFromDevice = true)
        }
    }

    override fun handle(commands: Flow<MyPublicationsCommand>): Flow<MyPublicationsEvent> = flow {
        commands.collect { command ->
            when (command) {
                is MyPublicationsCommand.Load -> emit(load(command.userId))

                // Список публикаций полезен и без статуса, поэтому его ошибка не показывается.
                MyPublicationsCommand.LoadAuthorStatus -> authorStatusRepository?.status()?.getOrNull()
                    ?.let { emit(MyPublicationsEvent.Internal.AuthorStatusLoaded(it)) }
                    ?: Unit

                is MyPublicationsCommand.RequestTrusted -> {
                    val result = authorStatusRepository?.requestTrusted(command.message)
                        ?: Result.failure(IllegalStateException("Заявки недоступны"))
                    emit(
                        result.fold(
                            onSuccess = { MyPublicationsEvent.Internal.TrustRequestSent(it) },
                            onFailure = {
                                if (it is CancellationException) throw it
                                MyPublicationsEvent.Internal.TrustRequestFailed(it)
                            },
                        ),
                    )
                }

                is MyPublicationsCommand.Unpublish -> {
                    val result: Result<Any> = when (val ref = command.ref) {
                        is PublicationRef.Recipe ->
                            recipeCatalogRepository.publishRecipe(ref.id, ContentVisibility.PRIVATE)
                        is PublicationRef.Product ->
                            catalogRepository.publishProduct(ref.id, ContentVisibility.PRIVATE)
                    }
                    emit(
                        result.fold(
                            onSuccess = { MyPublicationsEvent.Internal.Unpublished(command.ref) },
                            onFailure = {
                                if (it is CancellationException) throw it
                                MyPublicationsEvent.Internal.UnpublishFailed
                            },
                        ),
                    )
                }
            }
        }
    }
}

data class MyPublicationsUiState(
    val confirmTitle: String? = null,
    val content: Content = Content.Loading,
    val allowance: Allowance? = null,
    val trustMessage: String? = null,
) {
    /** [canRequest] — показать кнопку заявки на доверенный профиль. */
    data class Allowance(val title: String, val note: String, val canRequest: Boolean)

    sealed interface Content {
        data object Loading : Content
        data class Success(
            val recipes: List<PublicationItemUiModel>,
            val products: List<PublicationItemUiModel>,
        ) : Content

        data class Error(val message: String) : Content
    }
}

class MyPublicationsUiStateMapper : UiStateMapper<MyPublicationsState, MyPublicationsUiState> {
    override fun map(state: MyPublicationsState): MyPublicationsUiState {
        val content = when (val c = state.content) {
            MyPublicationsState.Content.Loading -> MyPublicationsUiState.Content.Loading
            MyPublicationsState.Content.Error ->
                MyPublicationsUiState.Content.Error("Не удалось загрузить публикации")
            is MyPublicationsState.Content.Success -> MyPublicationsUiState.Content.Success(
                recipes = c.publications.recipes.map { PublicationItemMapper.map(it, state.busy?.key) },
                products = c.publications.products.map { PublicationItemMapper.map(it, state.busy?.key) },
            )
        }
        val confirmTitle = (content as? MyPublicationsUiState.Content.Success)?.let { success ->
            (success.recipes + success.products).firstOrNull { it.ref == state.confirm }?.title
        }
        return MyPublicationsUiState(
            confirmTitle = confirmTitle,
            content = content,
            allowance = state.author?.let { allowance(it, state.isSendingRequest) },
            trustMessage = state.trustMessage,
        )
    }

    private fun allowance(author: AuthorStatus, isSending: Boolean): MyPublicationsUiState.Allowance {
        val limit = author.publishedLimit
            ?: return MyPublicationsUiState.Allowance(
                title = "Доверенный профиль",
                note = "Число опубликованных рецептов не ограничено",
                canRequest = false,
            )
        return MyPublicationsUiState.Allowance(
            title = "Опубликовано рецептов: ${author.publishedRecipes} из $limit",
            note = when (author.request) {
                TrustedRequestState.PENDING -> "Заявка на доверенный профиль ждёт решения администратора"
                TrustedRequestState.REJECTED -> "Заявку отклонили. Можно отправить ещё раз"
                TrustedRequestState.NONE, TrustedRequestState.APPROVED ->
                    "Ещё можно держать опубликованными 20 продуктов и 5 планов. Больше — с доверенным профилем"
            },
            canRequest = author.canRequestTrust && !isSending,
        )
    }
}

private val AuthorStatus.canRequestTrust: Boolean
    get() = publishedLimit != null && request != TrustedRequestState.PENDING
