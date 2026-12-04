package dev.andre.nutritionist.presentation.blocked

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class BlockedViewModel(
    update: BlockedUpdate,
    commandsFlowHandler: BlockedCommandsFlowHandler,
    private val uiStateMapper: BlockedUiStateMapper,
) : ViewModel() {

    private val store: Store<BlockedState, BlockedEvent.Ui, BlockedNews> = KoteaStoreFactory.create(
        initialState = BlockedState(),
        update = update,
        commandsFlowHandler = commandsFlowHandler,
        scope = viewModelScope,
    )

    val state: StateFlow<BlockedUiState> = store.state.map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    val news: Flow<BlockedNews> = store.news

    fun dispatch(event: BlockedEvent.Ui) {
        store.dispatch(event)
    }
}
