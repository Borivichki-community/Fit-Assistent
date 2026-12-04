package dev.andre.nutritionist.presentation.progressphotos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ProgressPhotosViewModel(
    update: ProgressPhotosUpdate,
    commandsFlowHandler: ProgressPhotosCommandsFlowHandler,
    private val uiStateMapper: ProgressPhotosUiStateMapper,
) : ViewModel() {

    private val store: Store<ProgressPhotosState, ProgressPhotosEvent.Ui, Nothing> = KoteaStoreFactory.create(
        initialState = ProgressPhotosState(),
        update = update,
        commandsFlowHandler = commandsFlowHandler,
        scope = viewModelScope,
    )

    val state: StateFlow<ProgressPhotosUiState> = store.state.map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    fun dispatch(event: ProgressPhotosEvent.Ui) {
        store.dispatch(event)
    }
}
