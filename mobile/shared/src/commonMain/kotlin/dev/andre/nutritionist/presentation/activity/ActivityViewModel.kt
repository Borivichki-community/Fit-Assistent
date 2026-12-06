package dev.andre.nutritionist.presentation.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ActivityViewModel(
    update: ActivityUpdate,
    commandsFlowHandler: ActivityCommandsFlowHandler,
    private val uiStateMapper: ActivityUiStateMapper,
) : ViewModel() {

    private val store: Store<ActivityState, ActivityEvent.Ui, ActivityNews> = KoteaStoreFactory.create(
        initialState = ActivityState(),
        update = update,
        commandsFlowHandler = commandsFlowHandler,
        scope = viewModelScope,
    )

    val state: StateFlow<ActivityUiState> = store.state.map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    val news: Flow<ActivityNews> = store.news

    fun dispatch(event: ActivityEvent.Ui) {
        store.dispatch(event)
    }
}
