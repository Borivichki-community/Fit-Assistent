package dev.andre.nutritionist.presentation.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ProgressViewModel(
    update: ProgressUpdate,
    commandsFlowHandler: ProgressCommandsFlowHandler,
    private val uiStateMapper: ProgressUiStateMapper,
) : ViewModel() {

    private val store: Store<ProgressState, ProgressEvent.Ui, ProgressNews> =
        KoteaStoreFactory.create(
            initialState = ProgressState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<ProgressUiState> =
        store.state
            .map(uiStateMapper::map)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = uiStateMapper.map(store.state.value),
            )

    val news: Flow<ProgressNews> = store.news

    fun dispatch(event: ProgressEvent.Ui) {
        store.dispatch(event)
    }
}
