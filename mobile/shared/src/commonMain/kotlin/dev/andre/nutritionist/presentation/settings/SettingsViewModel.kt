package dev.andre.nutritionist.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class SettingsViewModel(
    update: SettingsUpdate,
    commandsFlowHandler: SettingsCommandsFlowHandler,
    private val uiStateMapper: SettingsUiStateMapper,
) : ViewModel() {

    private val store: Store<SettingsState, SettingsEvent.Ui, SettingsNews> =
        KoteaStoreFactory.create(
            initialState = SettingsState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<SettingsUiState> =
        store.state
            .map(uiStateMapper::map)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = uiStateMapper.map(store.state.value),
            )

    val news: Flow<SettingsNews> = store.news

    fun dispatch(event: SettingsEvent.Ui) {
        store.dispatch(event)
    }
}
