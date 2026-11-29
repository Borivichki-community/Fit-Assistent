package dev.andre.nutritionist.presentation.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class NotificationsViewModel(
    update: NotificationsUpdate,
    commandsFlowHandler: NotificationsCommandsFlowHandler,
    private val uiStateMapper: NotificationsUiStateMapper,
) : ViewModel() {

    private val store: Store<NotificationsState, NotificationsEvent.Ui, NotificationsNews> =
        KoteaStoreFactory.create(
            initialState = NotificationsState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<NotificationsUiState> =
        store.state
            .map(uiStateMapper::map)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = uiStateMapper.map(store.state.value),
            )

    val news: Flow<NotificationsNews> = store.news

    fun dispatch(event: NotificationsEvent.Ui) {
        store.dispatch(event)
    }
}
