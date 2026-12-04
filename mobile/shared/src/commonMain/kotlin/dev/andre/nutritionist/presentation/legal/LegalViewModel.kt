package dev.andre.nutritionist.presentation.legal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class LegalViewModel(
    update: LegalUpdate,
    commandsFlowHandler: LegalCommandsFlowHandler,
    private val uiStateMapper: LegalUiStateMapper,
) : ViewModel() {

    private val store: Store<LegalState, LegalEvent.Ui, Nothing> = KoteaStoreFactory.create(
        initialState = LegalState(),
        update = update,
        commandsFlowHandler = commandsFlowHandler,
        scope = viewModelScope,
    )

    val state: StateFlow<LegalUiState> = store.state.map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    fun dispatch(event: LegalEvent.Ui) {
        store.dispatch(event)
    }
}
