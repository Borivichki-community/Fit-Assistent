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

class ClientDiaryViewModel(
    update: ClientDiaryUpdate,
    commandsFlowHandler: ClientDiaryCommandsFlowHandler,
    private val uiStateMapper: ClientDiaryUiStateMapper,
) : ViewModel() {

    private val store: Store<ClientDiaryState, ClientDiaryEvent.Ui, ClientDiaryNews> =
        KoteaStoreFactory.create(
            initialState = ClientDiaryState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<ClientDiaryUiState> =
        store.state
            .map(uiStateMapper::map)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = uiStateMapper.map(store.state.value),
            )

    val news: Flow<ClientDiaryNews> = store.news

    fun dispatch(event: ClientDiaryEvent.Ui) {
        store.dispatch(event)
    }
}
