package dev.andre.nutritionist.presentation.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class InboxViewModel(
    update: InboxUpdate,
    commandsFlowHandler: InboxCommandsFlowHandler,
    private val uiStateMapper: InboxUiStateMapper,
) : ViewModel() {

    private val store: Store<InboxState, InboxEvent.Ui, InboxNews> =
        KoteaStoreFactory.create(
            initialState = InboxState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<InboxUiState> =
        store.state
            .map(uiStateMapper::map)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = uiStateMapper.map(store.state.value),
            )

    val news: Flow<InboxNews> = store.news

    fun dispatch(event: InboxEvent.Ui) {
        store.dispatch(event)
    }
}
