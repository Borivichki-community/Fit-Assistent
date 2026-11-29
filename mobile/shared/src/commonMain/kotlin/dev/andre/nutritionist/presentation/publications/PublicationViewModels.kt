package dev.andre.nutritionist.presentation.publications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class MyPublicationsViewModel(
    update: MyPublicationsUpdate,
    commandsFlowHandler: MyPublicationsCommandsFlowHandler,
    private val uiStateMapper: MyPublicationsUiStateMapper,
) : ViewModel() {

    private val store: Store<MyPublicationsState, MyPublicationsEvent.Ui, MyPublicationsNews> =
        KoteaStoreFactory.create(
            initialState = MyPublicationsState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<MyPublicationsUiState> = store.state
        .map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    val news: Flow<MyPublicationsNews> = store.news

    fun dispatch(event: MyPublicationsEvent.Ui) = store.dispatch(event)
}

class AuthorPageViewModel(
    update: AuthorPageUpdate,
    commandsFlowHandler: AuthorPageCommandsFlowHandler,
    private val uiStateMapper: AuthorPageUiStateMapper,
) : ViewModel() {

    private val store: Store<AuthorPageState, AuthorPageEvent.Ui, AuthorPageNews> =
        KoteaStoreFactory.create(
            initialState = AuthorPageState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<AuthorPageUiState> = store.state
        .map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    val news: Flow<AuthorPageNews> = store.news

    fun dispatch(event: AuthorPageEvent.Ui) = store.dispatch(event)
}
