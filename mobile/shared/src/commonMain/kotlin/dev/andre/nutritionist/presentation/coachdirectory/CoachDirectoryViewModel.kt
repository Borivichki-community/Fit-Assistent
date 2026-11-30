package dev.andre.nutritionist.presentation.coachdirectory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class CoachDirectoryViewModel(
    update: CoachDirectoryUpdate,
    commandsFlowHandler: CoachDirectoryCommandsFlowHandler,
    private val uiStateMapper: CoachDirectoryUiStateMapper,
) : ViewModel() {

    private val store: Store<CoachDirectoryState, CoachDirectoryEvent.Ui, Nothing> = KoteaStoreFactory.create(
        initialState = CoachDirectoryState(),
        update = update,
        commandsFlowHandler = commandsFlowHandler,
        scope = viewModelScope,
    )

    val state: StateFlow<CoachDirectoryUiState> = store.state.map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    fun dispatch(event: CoachDirectoryEvent.Ui) {
        store.dispatch(event)
    }
}
