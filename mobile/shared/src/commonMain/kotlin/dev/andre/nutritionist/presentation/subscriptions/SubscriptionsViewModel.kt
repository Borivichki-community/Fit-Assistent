package dev.andre.nutritionist.presentation.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class SubscriptionsViewModel(
    update: SubscriptionsUpdate,
    commandsFlowHandler: SubscriptionsCommandsFlowHandler,
    private val uiStateMapper: SubscriptionsUiStateMapper,
) : ViewModel() {

    private val store: Store<SubscriptionsState, SubscriptionsEvent.Ui, SubscriptionsNews> = KoteaStoreFactory.create(
        initialState = SubscriptionsState(),
        update = update,
        commandsFlowHandler = commandsFlowHandler,
        scope = viewModelScope,
    )

    val state: StateFlow<SubscriptionsUiState> = store.state.map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    val news: Flow<SubscriptionsNews> = store.news

    fun dispatch(event: SubscriptionsEvent.Ui) {
        store.dispatch(event)
    }
}
