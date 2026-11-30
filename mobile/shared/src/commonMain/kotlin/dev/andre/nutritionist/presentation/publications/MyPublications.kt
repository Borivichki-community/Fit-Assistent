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

private const val OFFLINE_MESSAGE = "Нет сети: показаны публикации, сохранённые на устройстве"

data class MyPublicationsState(
    val userId: UserId = UserId(""),
    val confirm: PublicationRef? = null,
    val busy: PublicationRef? = null,
    val content: Content = Content.Loading,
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
    }

    sealed interface Internal : MyPublicationsEvent {
        data class Loaded(val publications: Publications, val isFromDevice: Boolean = false) : Internal
        data object LoadFailed : Internal
        data class Unpublished(val ref: PublicationRef) : Internal
        data object UnpublishFailed : Internal
    }
}

sealed interface MyPublicationsCommand {
    data class Load(val userId: UserId) : MyPublicationsCommand
    data class Unpublish(val ref: PublicationRef) : MyPublicationsCommand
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
                commands(MyPublicationsCommand.Load(event.userId))
            }

            MyPublicationsEvent.Ui.Retry -> {
                state { copy(content = MyPublicationsState.Content.Loading) }
                commands(MyPublicationsCommand.Load(state.userId))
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
) {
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
        return MyPublicationsUiState(confirmTitle = confirmTitle, content = content)
    }
}
