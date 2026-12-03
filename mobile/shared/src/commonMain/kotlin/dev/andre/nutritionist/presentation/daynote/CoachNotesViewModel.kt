package dev.andre.nutritionist.presentation.daynote

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class CoachNotesViewModel(
    update: CoachNotesUpdate,
    commandsFlowHandler: CoachNotesCommandsFlowHandler,
    private val uiStateMapper: CoachNotesUiStateMapper,
) : ViewModel() {

    private val store: Store<CoachNotesState, CoachNotesEvent.Ui, Nothing> =
        KoteaStoreFactory.create(
            initialState = CoachNotesState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<CoachNotesUiState> =
        store.state
            .map(uiStateMapper::map)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = uiStateMapper.map(store.state.value),
            )

    fun dispatch(event: CoachNotesEvent.Ui) {
        store.dispatch(event)
    }
}
