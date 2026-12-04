package dev.andre.nutritionist.presentation.coaching

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ClientEntryViewModel(
    update: ClientEntryUpdate,
    commandsFlowHandler: ClientEntryCommandsFlowHandler,
    private val uiStateMapper: ClientEntryUiStateMapper,
) : ViewModel() {

    private val store: Store<ClientEntryState, ClientEntryEvent.Ui, ClientEntryNews> = KoteaStoreFactory.create(
        initialState = ClientEntryState(),
        update = update,
        commandsFlowHandler = commandsFlowHandler,
        scope = viewModelScope,
    )

    val state: StateFlow<ClientEntryUiState> = store.state.map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    val news: Flow<ClientEntryNews> = store.news

    fun dispatch(event: ClientEntryEvent.Ui) {
        store.dispatch(event)
    }
}
